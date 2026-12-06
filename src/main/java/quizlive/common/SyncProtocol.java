package quizlive.common;

/**
 * Protocole texte du canal TCP de synchronisation (une commande par ligne).
 *
 * Client -> Serveur :
 *   HELLO pseudo      : ouverture de session (le pseudo doit être inscrit par RMI)
 *   READY             : le joueur est prêt
 *   PING              : battement de cœur (toutes les 2 s)
 *   BYE               : départ volontaire
 *
 * Serveur -> Client :
 *   WELCOME pseudo    : session acceptée
 *   ERROR message     : session refusée
 *   LOBBY prets total : nombre de joueurs prêts / connectés
 *   COUNTDOWN n       : compte à rebours commun avant la partie (3, 2, 1)
 *   TICK idQuestion secondesRestantes : chrono officiel, envoyé chaque seconde
 *   TIMEUP idQuestion : temps écoulé pour la question
 *   PONG              : réponse au PING
 */
public final class SyncProtocol {

    private SyncProtocol() { }

    public static final String HELLO = "HELLO";
    public static final String READY = "READY";
    public static final String PING = "PING";
    public static final String BYE = "BYE";

    public static final String WELCOME = "WELCOME";
    public static final String ERROR = "ERROR";
    public static final String LOBBY = "LOBBY";
    public static final String COUNTDOWN = "COUNTDOWN";
    public static final String TICK = "TICK";
    public static final String TIMEUP = "TIMEUP";
    public static final String PONG = "PONG";

    /** Délai sans PING au-delà duquel un joueur est considéré déconnecté. */
    public static final int TIMEOUT_MS = 6000;
}
