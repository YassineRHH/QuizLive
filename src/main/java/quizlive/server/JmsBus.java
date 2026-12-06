package quizlive.server;

import org.apache.activemq.ActiveMQConnectionFactory;
import quizlive.common.Config;
import quizlive.common.Question;
import quizlive.common.ScoreEntry;

import javax.jms.Connection;
import javax.jms.DeliveryMode;
import javax.jms.JMSException;
import javax.jms.MapMessage;
import javax.jms.MessageConsumer;
import javax.jms.MessageProducer;
import javax.jms.Session;
import java.util.List;
import java.util.Map;

/**
 * Partie JMS du serveur.
 *
 *  - Publie sur les Topics : questions, événements, classement, résultats personnels.
 *  - Consomme la Queue "quiz.reponses" avec un MessageListener (réception asynchrone).
 *
 * Une Session JMS n'est pas thread-safe : la session de publication est utilisée
 * par le thread du jeu ET par le thread du listener, donc les méthodes publier...
 * sont synchronized. Le listener a sa propre session.
 */
public class JmsBus {

    /** Callback appelé quand une réponse arrive dans la Queue. */
    public interface ReponseHandler {
        void reponseRecue(String pseudo, int questionId, int choix);
    }

    private Connection connexion;
    private Session sessionPublication;
    private MessageProducer prodQuestions;
    private MessageProducer prodEvenements;
    private MessageProducer prodClassement;
    private MessageProducer prodResultats;
    private volatile boolean arrete;

    public void demarrer(ReponseHandler handler) throws JMSException {
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(Config.jmsUrl());
        connexion = factory.createConnection();
        connexion.setClientID("quizlive-serveur");

        // --- Session de publication (non transactionnelle) ---
        sessionPublication = connexion.createSession(false, Session.AUTO_ACKNOWLEDGE);
        prodQuestions = creerProducteur(Config.TOPIC_QUESTIONS);
        prodEvenements = creerProducteur(Config.TOPIC_EVENEMENTS);
        prodClassement = creerProducteur(Config.TOPIC_CLASSEMENT);
        prodResultats = creerProducteur(Config.TOPIC_RESULTATS);

        // --- Consommateur de la Queue des réponses (point à point) ---
        Session sessionReponses = connexion.createSession(false, Session.AUTO_ACKNOWLEDGE);
        MessageConsumer consommateur = sessionReponses.createConsumer(
                sessionReponses.createQueue(Config.QUEUE_REPONSES));
        consommateur.setMessageListener(message -> {
            try {
                if (message instanceof MapMessage) {
                    MapMessage m = (MapMessage) message;
                    handler.reponseRecue(m.getString("pseudo"), m.getInt("questionId"), m.getInt("choix"));
                }
            } catch (Exception e) {
                Log.erreur("JMS", "réponse illisible", e);
            }
        });

        connexion.start();
        Log.info("JMS", "Connecté au broker " + Config.jmsUrl()
                + " - écoute de la Queue " + Config.QUEUE_REPONSES);
    }

    private MessageProducer creerProducteur(String topic) throws JMSException {
        MessageProducer p = sessionPublication.createProducer(sessionPublication.createTopic(topic));
        p.setDeliveryMode(DeliveryMode.NON_PERSISTENT); // jeu en direct : inutile d'écrire sur disque
        return p;
    }

    /** Diffuse une question à tous les joueurs (Topic). */
    public synchronized void publierQuestion(Question q, int index, int total, long finAt) {
        if (arrete) {
            return;
        }
        try {
            MapMessage m = sessionPublication.createMapMessage();
            m.setInt("questionId", q.getId());
            m.setInt("index", index);
            m.setInt("total", total);
            m.setString("theme", q.getTheme());
            m.setString("enonce", q.getEnonce());
            String[] choix = q.getChoix();
            for (int i = 0; i < 4; i++) {
                m.setString("choix" + i, choix[i]);
            }
            m.setInt("duree", q.getDureeSecondes());
            m.setLong("finAt", finAt);
            prodQuestions.send(m);
            Log.info("JMS", "Topic " + Config.TOPIC_QUESTIONS + " <- question " + index + "/" + total
                    + " : " + q.getEnonce());
        } catch (JMSException e) {
            Log.erreur("JMS", "publication de la question", e);
        }
    }

    /** Publie un événement de partie (Topic). Les valeurs sont des String, Integer ou Long. */
    public synchronized void publierEvenement(String type, Map<String, Object> donnees) {
        if (arrete) {
            return;
        }
        try {
            MapMessage m = sessionPublication.createMapMessage();
            m.setString("type", type);
            m.setStringProperty("type", type); // propriété : permet un filtrage par sélecteur
            for (Map.Entry<String, Object> e : donnees.entrySet()) {
                m.setObject(e.getKey(), e.getValue());
            }
            prodEvenements.send(m);
        } catch (JMSException e) {
            Log.erreur("JMS", "publication de l'événement " + type, e);
        }
    }

    /** Publie le classement complet (Topic). */
    public synchronized void publierClassement(List<ScoreEntry> classement) {
        if (arrete) {
            return;
        }
        try {
            MapMessage m = sessionPublication.createMapMessage();
            m.setInt("n", classement.size());
            for (int i = 0; i < classement.size(); i++) {
                m.setString("e" + i, classement.get(i).encoder());
            }
            prodClassement.send(m);
        } catch (JMSException e) {
            Log.erreur("JMS", "publication du classement", e);
        }
    }

    /**
     * Publie le résultat personnel d'un joueur. Le pseudo est mis en PROPRIÉTÉ du message :
     * chaque client s'abonne avec le sélecteur  pseudo = 'sonPseudo'  et ne reçoit que ses résultats.
     */
    public synchronized void publierResultat(String pseudo, int questionId, boolean correct,
                                             int points, int bonusSerie, int score, int serie) {
        if (arrete) {
            return;
        }
        try {
            MapMessage m = sessionPublication.createMapMessage();
            m.setStringProperty("pseudo", pseudo);
            m.setInt("questionId", questionId);
            m.setBoolean("correct", correct);
            m.setInt("points", points);
            m.setInt("bonusSerie", bonusSerie);
            m.setInt("score", score);
            m.setInt("serie", serie);
            prodResultats.send(m);
        } catch (JMSException e) {
            Log.erreur("JMS", "publication du résultat de " + pseudo, e);
        }
    }

    public void arreter() {
        arrete = true;
        try {
            if (connexion != null) {
                connexion.close();
            }
        } catch (JMSException e) {
            // le broker s'arrête en même temps : rien à faire
        }
    }
}
