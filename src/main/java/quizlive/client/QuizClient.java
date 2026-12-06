package quizlive.client;

import org.apache.activemq.ActiveMQConnectionFactory;
import quizlive.common.Config;
import quizlive.common.IQuizService;
import quizlive.common.QuizException;
import quizlive.common.ScoreEntry;
import quizlive.common.SyncProtocol;

import javax.jms.Connection;
import javax.jms.JMSException;
import javax.jms.MapMessage;
import javax.jms.Message;
import javax.jms.MessageConsumer;
import javax.jms.MessageProducer;
import javax.jms.Session;
import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Façade réseau d'un client QuizLive : elle cache les trois technologies à l'interface.
 *
 *  - RMI + JNDI : lookup du service, inscription, appels de gestion ;
 *  - JMS        : abonnement aux Topics, envoi des réponses dans la Queue, chat ;
 *  - TCP        : session de synchronisation (joueur uniquement).
 */
public class QuizClient {

    private final String host;
    private final List<QuizListener> ecouteurs = new CopyOnWriteArrayList<>();

    private IQuizService service;
    private Connection connexionJms;
    private Session sessionEnvoi;
    private MessageProducer prodReponses;
    private MessageProducer prodChat;
    private String pseudo;

    private Socket socket;
    private PrintWriter sortieTcp;
    private volatile boolean actif;
    private volatile long dernierPing;

    public QuizClient(String host) {
        this.host = host == null || host.isBlank() ? "localhost" : host.trim();
        System.setProperty("quizlive.host", this.host);
    }

    public void ajouterEcouteur(QuizListener l) {
        ecouteurs.add(l);
    }

    public String getPseudo() {
        return pseudo;
    }

    public String getHost() {
        return host;
    }

    public IQuizService service() {
        return service;
    }

    // =====================================================================
    //  1. RMI + JNDI
    // =====================================================================

    /** Recherche le service distant dans l'annuaire JNDI (registre RMI du serveur). */
    public void connecterRmi() throws NamingException {
        Hashtable<String, String> env = new Hashtable<>();
        env.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.rmi.registry.RegistryContextFactory");
        env.put(Context.PROVIDER_URL, Config.rmiUrl());
        Context ctx = new InitialContext(env);
        service = (IQuizService) ctx.lookup(Config.JNDI_NAME);
    }

    // =====================================================================
    //  Connexion complète d'un joueur : RMI -> JMS -> TCP
    // =====================================================================

    /** Renvoie le message de bienvenue du serveur. */
    public String connecterJoueur(String pseudoVoulu) throws Exception {
        connecterRmi();
        String bienvenue = service.inscrire(pseudoVoulu);   // RMI : peut lever QuizException
        pseudo = pseudoVoulu.trim();
        connecterJms("joueur-" + pseudo + "-" + System.currentTimeMillis(), true);
        connecterTcp();
        return bienvenue;
    }

    /** Connexion de l'animateur : RMI (avec vérification du code) + JMS, sans session TCP. */
    public void connecterAnimateur(String code) throws Exception {
        connecterRmi();
        if (!service.verifierAnimateur(code)) {
            throw new QuizException("Code animateur incorrect.");
        }
        pseudo = "Animateur";
        connecterJms("animateur-" + System.currentTimeMillis(), false);
    }

    // =====================================================================
    //  2. JMS
    // =====================================================================

    private void connecterJms(String clientId, boolean joueur) throws JMSException {
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(Config.jmsUrl());
        connexionJms = factory.createConnection();
        connexionJms.setClientID(clientId);
        connexionJms.setExceptionListener(e -> notifierPerte("JMS", e.getMessage()));

        // Session de réception : tous les listeners de cette session sont appelés
        // l'un après l'autre par le même thread JMS
        Session reception = connexionJms.createSession(false, Session.AUTO_ACKNOWLEDGE);

        // Consommateur RÉTROACTIF : un joueur qui arrive en cours de question reçoit la question actuelle
        reception.createConsumer(reception.createTopic(Config.TOPIC_QUESTIONS + "?consumer.retroactive=true"))
                .setMessageListener(this::surQuestion);
        reception.createConsumer(reception.createTopic(Config.TOPIC_EVENEMENTS))
                .setMessageListener(this::surEvenement);
        reception.createConsumer(reception.createTopic(Config.TOPIC_CLASSEMENT))
                .setMessageListener(this::surClassement);
        reception.createConsumer(reception.createTopic(Config.TOPIC_CHAT))
                .setMessageListener(this::surChat);
        if (joueur) {
            // SÉLECTEUR JMS : le broker ne transmet que les résultats de CE joueur
            MessageConsumer c = reception.createConsumer(
                    reception.createTopic(Config.TOPIC_RESULTATS), "pseudo = '" + pseudo + "'");
            c.setMessageListener(this::surResultat);
        }

        // Session d'envoi (utilisée par le thread Swing)
        sessionEnvoi = connexionJms.createSession(false, Session.AUTO_ACKNOWLEDGE);
        prodReponses = sessionEnvoi.createProducer(sessionEnvoi.createQueue(Config.QUEUE_REPONSES));
        prodChat = sessionEnvoi.createProducer(sessionEnvoi.createTopic(Config.TOPIC_CHAT));

        connexionJms.start();
    }

    /** Envoie une réponse dans la Queue (point à point : seul le serveur la consomme). */
    public synchronized void envoyerReponse(int questionId, int choix) throws JMSException {
        MapMessage m = sessionEnvoi.createMapMessage();
        m.setString("pseudo", pseudo);
        m.setInt("questionId", questionId);
        m.setInt("choix", choix);
        prodReponses.send(m);
    }

    /** Publie un message de chat ou une réaction (Topic : tout le monde le reçoit). */
    public synchronized void envoyerChat(String texte, boolean reaction) throws JMSException {
        if (texte == null || texte.isBlank()) {
            return;
        }
        MapMessage m = sessionEnvoi.createMapMessage();
        m.setString("pseudo", pseudo);
        m.setString("texte", texte.length() > 200 ? texte.substring(0, 200) : texte);
        m.setBoolean("reaction", reaction);
        prodChat.send(m);
    }

    private void surQuestion(Message message) {
        try {
            MapMessage m = (MapMessage) message;
            String[] choix = new String[4];
            for (int i = 0; i < 4; i++) {
                choix[i] = m.getString("choix" + i);
            }
            QuestionInfo q = new QuestionInfo(m.getInt("questionId"), m.getInt("index"), m.getInt("total"),
                    m.getString("theme"), m.getString("enonce"), choix, m.getInt("duree"), m.getLong("finAt"));
            for (QuizListener l : ecouteurs) {
                l.question(q);
            }
        } catch (Exception e) {
            System.err.println("[JMS] question illisible : " + e.getMessage());
        }
    }

    private void surEvenement(Message message) {
        try {
            MapMessage m = (MapMessage) message;
            String type = m.getString("type");
            Map<String, Object> donnees = new HashMap<>();
            Enumeration<?> noms = m.getMapNames();
            while (noms.hasMoreElements()) {
                String n = (String) noms.nextElement();
                donnees.put(n, m.getObject(n));
            }
            if ("REVELATION".equals(type)) {
                int[] d = new int[4];
                for (int i = 0; i < 4; i++) {
                    d[i] = m.getInt("d" + i);
                }
                for (QuizListener l : ecouteurs) {
                    l.revelation(m.getInt("questionId"), m.getInt("bonne"), m.getString("texteBonne"),
                            d, m.getInt("recues"));
                }
            }
            for (QuizListener l : ecouteurs) {
                l.evenement(type, donnees);
            }
        } catch (Exception e) {
            System.err.println("[JMS] événement illisible : " + e.getMessage());
        }
    }

    private void surClassement(Message message) {
        try {
            MapMessage m = (MapMessage) message;
            int n = m.getInt("n");
            List<ScoreEntry> liste = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                liste.add(ScoreEntry.decoder(i + 1, m.getString("e" + i)));
            }
            for (QuizListener l : ecouteurs) {
                l.classement(liste);
            }
        } catch (Exception e) {
            System.err.println("[JMS] classement illisible : " + e.getMessage());
        }
    }

    private void surChat(Message message) {
        try {
            MapMessage m = (MapMessage) message;
            for (QuizListener l : ecouteurs) {
                l.chat(m.getString("pseudo"), m.getString("texte"), m.getBoolean("reaction"));
            }
        } catch (Exception e) {
            System.err.println("[JMS] chat illisible : " + e.getMessage());
        }
    }

    private void surResultat(Message message) {
        try {
            MapMessage m = (MapMessage) message;
            for (QuizListener l : ecouteurs) {
                l.resultat(m.getInt("questionId"), m.getBoolean("correct"), m.getInt("points"),
                        m.getInt("bonusSerie"), m.getInt("score"), m.getInt("serie"));
            }
        } catch (Exception e) {
            System.err.println("[JMS] résultat illisible : " + e.getMessage());
        }
    }

    // =====================================================================
    //  3. TCP : session de synchronisation
    // =====================================================================

    private void connecterTcp() throws IOException, QuizException {
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, Config.SYNC_PORT), 5000);
        BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        sortieTcp = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);

        envoyerTcp(SyncProtocol.HELLO + " " + pseudo);
        String reponse = in.readLine();
        if (reponse == null || !reponse.startsWith(SyncProtocol.WELCOME)) {
            socket.close();
            throw new QuizException(reponse == null ? "Le serveur a fermé la connexion TCP"
                    : reponse.replaceFirst("^" + SyncProtocol.ERROR + " ", ""));
        }
        actif = true;

        // Thread de lecture : commandes envoyées par le serveur
        Thread lecteur = new Thread(() -> lireTcp(in), "tcp-lecture");
        lecteur.setDaemon(true);
        lecteur.start();

        // Thread battement de cœur : PING toutes les 2 secondes
        Thread coeur = new Thread(() -> {
            while (actif) {
                dernierPing = System.currentTimeMillis();
                envoyerTcp(SyncProtocol.PING);
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "tcp-ping");
        coeur.setDaemon(true);
        coeur.start();
    }

    private synchronized void envoyerTcp(String ligne) {
        if (sortieTcp != null) {
            sortieTcp.println(ligne);
        }
    }

    public void signalerPret() {
        envoyerTcp(SyncProtocol.READY);
    }

    private void lireTcp(BufferedReader in) {
        try {
            String ligne;
            while ((ligne = in.readLine()) != null) {
                String[] p = ligne.split(" ");
                switch (p[0]) {
                    case SyncProtocol.PONG:
                        long ms = System.currentTimeMillis() - dernierPing;
                        ecouteurs.forEach(l -> l.latence(ms));
                        break;
                    case SyncProtocol.LOBBY:
                        ecouteurs.forEach(l -> l.lobby(Integer.parseInt(p[1]), Integer.parseInt(p[2])));
                        break;
                    case SyncProtocol.COUNTDOWN:
                        ecouteurs.forEach(l -> l.compteARebours(Integer.parseInt(p[1])));
                        break;
                    case SyncProtocol.TICK:
                        ecouteurs.forEach(l -> l.tick(Integer.parseInt(p[1]), Integer.parseInt(p[2])));
                        break;
                    case SyncProtocol.TIMEUP:
                        ecouteurs.forEach(l -> l.tempsEcoule(Integer.parseInt(p[1])));
                        break;
                    default:
                        break;
                }
            }
            if (actif) {
                notifierPerte("TCP", "Le serveur a fermé la connexion");
            }
        } catch (IOException e) {
            if (actif) {
                notifierPerte("TCP", "Connexion au serveur perdue");
            }
        }
    }

    private void notifierPerte(String techno, String message) {
        for (QuizListener l : ecouteurs) {
            l.connexionPerdue(techno, message);
        }
    }

    // =====================================================================
    //  Déconnexion
    // =====================================================================

    public void deconnecter() {
        actif = false;
        envoyerTcp(SyncProtocol.BYE);
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
            // fermeture
        }
        try {
            if (connexionJms != null) {
                connexionJms.close();
            }
        } catch (JMSException ignored) {
            // fermeture
        }
    }
}
