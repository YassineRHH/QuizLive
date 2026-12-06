package quizlive.common;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

/**
 * Interface distante RMI : la "logique distribuée" du quiz.
 *
 * On utilise RMI (appel synchrone) pour les actions qui attendent
 * une réponse immédiate : inscription, gestion des questions,
 * lancement d'une partie, consultation du classement.
 * Le déroulement en direct de la partie passe, lui, par JMS (asynchrone).
 */
public interface IQuizService extends Remote {

    // ---------- Joueurs ----------

    /** Inscrit un joueur. Renvoie un message de bienvenue, ou lève une erreur si le pseudo est pris. */
    String inscrire(String pseudo) throws RemoteException, QuizException;

    /** Liste des joueurs inscrits avec leur état (connecté ou non). */
    List<ScoreEntry> getJoueurs() throws RemoteException;

    /** Classement actuel. */
    List<ScoreEntry> getClassement() throws RemoteException;

    /** État de la partie : EN_ATTENTE, EN_COURS ou TERMINEE (+ détails). */
    String getEtatPartie() throws RemoteException;

    // ---------- Animateur (protégé par un code) ----------

    /** Vérifie le code animateur. */
    boolean verifierAnimateur(String code) throws RemoteException;

    /** Thèmes disponibles avec leur nombre de questions, ex : "DAR (8)". */
    List<String> getThemes() throws RemoteException;

    /** Questions d'un thème ("Tous" pour toutes). */
    List<Question> getQuestions(String theme) throws RemoteException;

    /** Ajoute une question à la banque. Renvoie son identifiant. */
    int ajouterQuestion(Question q, String codeAnimateur) throws RemoteException, QuizException;

    /** Lance une partie : la diffusion se fait ensuite par JMS et la synchronisation par TCP. */
    void lancerPartie(String theme, int nbQuestions, String codeAnimateur) throws RemoteException, QuizException;

    /** Arrête la partie en cours. */
    void arreterPartie(String codeAnimateur) throws RemoteException, QuizException;

    /** Remet les scores à zéro pour une nouvelle partie. */
    void reinitialiserScores(String codeAnimateur) throws RemoteException, QuizException;
}
