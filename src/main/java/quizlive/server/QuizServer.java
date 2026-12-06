package quizlive.server;

import org.apache.activemq.broker.BrokerService;
import org.apache.activemq.broker.region.policy.LastImageSubscriptionRecoveryPolicy;
import org.apache.activemq.broker.region.policy.PolicyEntry;
import org.apache.activemq.broker.region.policy.PolicyMap;
import quizlive.common.Config;

import javax.naming.Context;
import javax.naming.InitialContext;
import java.rmi.registry.LocateRegistry;
import java.util.List;

/**
 * Point d'entrée du serveur QuizLive. Il démarre, dans l'ordre :
 *  1. le broker JMS ActiveMQ embarqué (comme dans le TP7) ;
 *  2. le bus JMS du serveur (publication des Topics, écoute de la Queue des réponses) ;
 *  3. l'annuaire RMI et la publication du service via JNDI (comme dans le TP5) ;
 *  4. le serveur TCP multi-threads de synchronisation (comme dans le TP3).
 *
 * Lancement : java -cp QuizLive.jar quizlive.server.QuizServer
 * Options   : -Dquizlive.host=IP_DU_SERVEUR  -Dquizlive.code=CODE_ANIMATEUR
 */
public class QuizServer {

    public static void main(String[] args) {
        try {
            String code = System.getProperty("quizlive.code", Config.CODE_ANIMATEUR_DEFAUT);
            // Adresse annoncée aux clients RMI (indispensable quand les clients sont sur d'autres machines)
            System.setProperty("java.rmi.server.hostname", Config.host());

            System.out.println("==============================================");
            System.out.println("   QuizLive - serveur de quiz réparti");
            System.out.println("==============================================");

            // ---------- 1. Broker JMS embarqué ----------
            BrokerService broker = demarrerBroker();

            // ---------- 2. Objets métier + bus JMS ----------
            QuestionBank banque = new QuestionBank();
            PlayerRegistry registre = new PlayerRegistry();
            JmsBus jms = new JmsBus();
            GameEngine moteur = new GameEngine(banque, registre, jms);
            jms.demarrer(moteur);

            // ---------- 3. RMI + JNDI ----------
            LocateRegistry.createRegistry(Config.RMI_PORT);
            Log.info("RMI", "Annuaire RMI démarré sur le port " + Config.RMI_PORT);
            QuizServiceImpl service = new QuizServiceImpl(banque, registre, moteur, code);
            // InitialContext lit jndi.properties (factory RMI + URL de l'annuaire)
            Context ctx = new InitialContext();
            ctx.rebind(Config.JNDI_NAME, service);
            Log.info("JNDI", "Service publié sous le nom « " + Config.JNDI_NAME + " » ("
                    + ctx.getEnvironment().get(Context.PROVIDER_URL) + ")");

            // ---------- 4. Serveur TCP de synchronisation ----------
            SyncServer sync = new SyncServer(registre, moteur);
            moteur.setSyncServer(sync);
            Thread tcp = new Thread(sync, "serveur-tcp");
            tcp.start();

            Log.info("JEU", "Serveur prêt. Code animateur : " + code);

            // Arrêt propre (Ctrl+C ou bouton Stop de l'IDE)
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                Log.info("JEU", "Arrêt du serveur...");
                sync.arreter();
                jms.arreter();
                try {
                    broker.stop();
                } catch (Exception ignored) {
                    // arrêt
                }
            }));

            tcp.join();
        } catch (Exception e) {
            Log.erreur("JEU", "Impossible de démarrer le serveur", e);
            e.printStackTrace();
            System.exit(1);
        }
    }

    private static BrokerService demarrerBroker() throws Exception {
        BrokerService broker = new BrokerService();
        broker.setBrokerName("quizlive");
        broker.setPersistent(false);
        broker.setUseJmx(false);
        broker.addConnector("tcp://0.0.0.0:61617" + Config.JMS_PORT);

        // Politique "dernière image" sur les Topics du quiz : le broker garde le dernier
        // message de chaque Topic. Un joueur qui rejoint en retard avec un consommateur
        // rétroactif (?consumer.retroactive=true) reçoit donc la question en cours.
        PolicyEntry politique = new PolicyEntry();
        politique.setTopic("quiz.>");
        politique.setSubscriptionRecoveryPolicy(new LastImageSubscriptionRecoveryPolicy());
        PolicyMap carte = new PolicyMap();
        carte.setPolicyEntries(List.of(politique));
        broker.setDestinationPolicy(carte);

        broker.start();
        broker.waitUntilStarted();
        Log.info("JMS", "Broker ActiveMQ embarqué démarré sur tcp://0.0.0.0:" + Config.JMS_PORT);
        return broker;
    }
}
