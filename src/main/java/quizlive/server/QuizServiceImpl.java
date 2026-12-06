package quizlive.server;

import quizlive.common.IQuizService;
import quizlive.common.Question;
import quizlive.common.QuizException;
import quizlive.common.ScoreEntry;

import java.rmi.RemoteException;
import java.rmi.server.RemoteServer;
import java.rmi.server.ServerNotActiveException;
import java.rmi.server.UnicastRemoteObject;
import java.util.List;

/**
 * Implémentation du service RMI.
 * Chaque appel distant est exécuté par un thread RMI : les objets partagés
 * (banque de questions, registre des joueurs, moteur) sont thread-safe.
 */
public class QuizServiceImpl extends UnicastRemoteObject implements IQuizService {

    private static final long serialVersionUID = 1L;

    private final transient QuestionBank banque;
    private final transient PlayerRegistry registre;
    private final transient GameEngine moteur;
    private final String codeAnimateur;

    public QuizServiceImpl(QuestionBank banque, PlayerRegistry registre, GameEngine moteur,
                           String codeAnimateur) throws RemoteException {
        super();
        this.banque = banque;
        this.registre = registre;
        this.moteur = moteur;
        this.codeAnimateur = codeAnimateur;
    }

    private static String client() {
        try {
            return RemoteServer.getClientHost();
        } catch (ServerNotActiveException e) {
            return "?";
        }
    }

    private void verifierCode(String code) throws QuizException {
        if (!codeAnimateur.equals(code)) {
            Log.info("RMI", "Code animateur refusé (client " + client() + ")");
            throw new QuizException("Code animateur incorrect.");
        }
    }

    // ---------- Joueurs ----------

    @Override
    public String inscrire(String pseudo) throws QuizException {
        String p = pseudo == null ? null : pseudo.trim();
        String erreur = PlayerRegistry.validerPseudo(p);
        if (erreur != null) {
            throw new QuizException(erreur);
        }
        if (!registre.inscrire(p)) {
            throw new QuizException("Le pseudo « " + p + " » est déjà utilisé par un joueur connecté.");
        }
        Log.info("RMI", "inscrire(\"" + p + "\") depuis " + client());
        return "Bienvenue " + p + " ! " + moteur.description();
    }

    @Override
    public List<ScoreEntry> getJoueurs() {
        return registre.classement();
    }

    @Override
    public List<ScoreEntry> getClassement() {
        return registre.classement();
    }

    @Override
    public String getEtatPartie() {
        return moteur.description();
    }

    // ---------- Animateur ----------

    @Override
    public boolean verifierAnimateur(String code) {
        boolean ok = codeAnimateur.equals(code);
        Log.info("RMI", "verifierAnimateur depuis " + client() + " : " + (ok ? "accepté" : "refusé"));
        return ok;
    }

    @Override
    public List<String> getThemes() {
        return banque.getThemes();
    }

    @Override
    public List<Question> getQuestions(String theme) {
        return banque.getQuestions(theme);
    }

    @Override
    public int ajouterQuestion(Question q, String code) throws QuizException {
        verifierCode(code);
        int id = banque.ajouter(q);
        Log.info("RMI", "ajouterQuestion -> #" + id + " [" + q.getTheme() + "] " + q.getEnonce());
        return id;
    }

    @Override
    public void lancerPartie(String theme, int nbQuestions, String code) throws QuizException {
        verifierCode(code);
        if (nbQuestions < 1 || nbQuestions > 50) {
            throw new QuizException("Le nombre de questions doit être entre 1 et 50.");
        }
        Log.info("RMI", "lancerPartie(" + theme + ", " + nbQuestions + ") depuis " + client());
        moteur.lancer(theme, nbQuestions);
    }

    @Override
    public void arreterPartie(String code) throws QuizException {
        verifierCode(code);
        Log.info("RMI", "arreterPartie depuis " + client());
        moteur.arreter();
    }

    @Override
    public void reinitialiserScores(String code) throws QuizException {
        verifierCode(code);
        moteur.reinitialiser();
    }
}
