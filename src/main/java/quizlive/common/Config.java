package quizlive.common;

/**
 * Configuration partagée par le serveur et les clients :
 * ports réseau et noms des destinations JMS.
 *
 * L'adresse du serveur peut être changée au lancement avec
 * -Dquizlive.host=192.168.1.15 (par défaut : localhost).
 */
public final class Config {

    private Config() { }

    /** Adresse de la machine qui héberge le serveur QuizLive. */
    public static String host() {
        return System.getProperty("quizlive.host", "localhost");
    }

    // ---------- Ports ----------
    /** Broker JMS ActiveMQ (protocole OpenWire). */
    public static final int JMS_PORT = 61616;
    /** Annuaire RMI (rmiregistry) utilisé par JNDI. */
    public static final int RMI_PORT = 1099;
    /** Canal TCP de synchronisation des joueurs. */
    public static final int SYNC_PORT = 5555;

    /** Nom JNDI sous lequel le service RMI est publié. */
    public static final String JNDI_NAME = "QuizService";

    /** Code secret demandé à l'animateur (lancer une partie, ajouter des questions). */
    public static final String CODE_ANIMATEUR_DEFAUT = "DAR2026";

    // ---------- Destinations JMS ----------
    /** Topic : diffusion des questions à tous les joueurs (consommateur rétroactif). */
    public static final String TOPIC_QUESTIONS  = "quiz.questions";
    /** Topic : événements de partie (révélation, arrivée/départ de joueurs, fin). */
    public static final String TOPIC_EVENEMENTS = "quiz.evenements";
    /** Topic : classement mis à jour après chaque question. */
    public static final String TOPIC_CLASSEMENT = "quiz.classement";
    /** Topic : chat et réactions des joueurs. */
    public static final String TOPIC_CHAT       = "quiz.chat";
    /** Topic : résultat personnel de chaque réponse (filtré par sélecteur sur "pseudo"). */
    public static final String TOPIC_RESULTATS  = "quiz.resultats";
    /** Queue : réponses des joueurs vers le serveur (point à point). */
    public static final String QUEUE_REPONSES   = "quiz.reponses";

    public static String jmsUrl() {
        return "tcp://" + host() + ":" + JMS_PORT;
    }

    public static String rmiUrl() {
        return "rmi://" + host() + ":" + RMI_PORT;
    }
}
