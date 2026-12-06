package quizlive.server;

import quizlive.common.Question;
import quizlive.common.QuizException;
import quizlive.common.ScoreEntry;
import quizlive.common.SyncProtocol;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Moteur de jeu : déroule une partie dans son propre thread.
 *
 * Pour chaque question :
 *  1. JMS  : la question est publiée sur le Topic quiz.questions ;
 *  2. TCP  : le serveur envoie à tous le chrono officiel (TICK) chaque seconde ;
 *  3. JMS  : les réponses arrivent dans la Queue quiz.reponses (thread du listener) ;
 *  4. JMS  : révélation de la bonne réponse + statistiques, puis nouveau classement.
 *
 * Le thread du jeu et le thread JMS des réponses partagent l'état de la question
 * en cours : l'accès est protégé par le verrou "lock".
 */
public class GameEngine implements SyncServer.Ecouteur, JmsBus.ReponseHandler {

    public enum Etat { EN_ATTENTE, EN_COURS, TERMINEE }

    /** Points de base d'une bonne réponse + bonus de rapidité maximum. */
    private static final int POINTS_BASE = 500;
    private static final int BONUS_RAPIDITE_MAX = 500;
    /** Bonus de série : +100 par bonne réponse consécutive à partir de la 2e (max +300). */
    private static final int BONUS_SERIE = 100;
    private static final int BONUS_SERIE_MAX = 300;
    private static final int PAUSE_ENTRE_QUESTIONS_MS = 5000;

    private final QuestionBank banque;
    private final PlayerRegistry registre;
    private final JmsBus jms;
    private SyncServer sync;

    private final Object lock = new Object();
    private volatile Etat etat = Etat.EN_ATTENTE;
    private volatile boolean arretDemande;
    private Thread threadJeu;

    // --- État de la question en cours (protégé par lock) ---
    private Question questionCourante;
    private long debutQuestion;
    private long finQuestion;
    private final Map<String, Integer> reponses = new HashMap<>();
    private String themeCourant = "";
    private int indexCourant;
    private int totalCourant;

    public GameEngine(QuestionBank banque, PlayerRegistry registre, JmsBus jms) {
        this.banque = banque;
        this.registre = registre;
        this.jms = jms;
    }

    public void setSyncServer(SyncServer sync) {
        this.sync = sync;
    }

    public Etat getEtat() {
        return etat;
    }

    public String description() {
        synchronized (lock) {
            switch (etat) {
                case EN_COURS:
                    return "EN_COURS : " + themeCourant + " - question " + indexCourant + "/" + totalCourant;
                case TERMINEE:
                    return "TERMINEE";
                default:
                    return "EN_ATTENTE : " + registre.nbConnectes() + " joueur(s) connecté(s), "
                            + registre.nbPrets() + " prêt(s)";
            }
        }
    }

    // =====================================================================
    //  Lancement / arrêt (appelés par les threads RMI)
    // =====================================================================

    public synchronized void lancer(String theme, int nbQuestions) throws QuizException {
        if (etat == Etat.EN_COURS) {
            throw new QuizException("Une partie est déjà en cours.");
        }
        if (registre.nbConnectes() == 0) {
            throw new QuizException("Aucun joueur connecté : attendez que des joueurs rejoignent la partie.");
        }
        List<Question> questions = banque.tirer(theme, nbQuestions);
        if (questions.isEmpty()) {
            throw new QuizException("Aucune question pour le thème « " + QuestionBank.nettoyerTheme(theme) + " ».");
        }
        arretDemande = false;
        etat = Etat.EN_COURS;
        String nomTheme = QuestionBank.nettoyerTheme(theme);
        threadJeu = new Thread(() -> deroulerPartie(nomTheme, questions), "moteur-de-jeu");
        threadJeu.start();
    }

    public synchronized void arreter() throws QuizException {
        if (etat != Etat.EN_COURS) {
            throw new QuizException("Aucune partie en cours.");
        }
        arretDemande = true;
        threadJeu.interrupt();
    }

    public synchronized void reinitialiser() throws QuizException {
        if (etat == Etat.EN_COURS) {
            throw new QuizException("Impossible pendant une partie.");
        }
        registre.reinitialiserScores();
        etat = Etat.EN_ATTENTE;
        jms.publierClassement(registre.classement());
        jms.publierEvenement("REINITIALISATION", Map.of());
        sync.diffuserLobby();
        Log.info("JEU", "Scores remis à zéro");
    }

    // =====================================================================
    //  Déroulement d'une partie (thread "moteur-de-jeu")
    // =====================================================================

    private void deroulerPartie(String theme, List<Question> questions) {
        int total = questions.size();
        Log.info("JEU", "=== Nouvelle partie : " + theme + ", " + total + " question(s) ===");
        synchronized (lock) {
            themeCourant = theme;
            totalCourant = total;
            indexCourant = 0;
        }
        jms.publierEvenement("PARTIE_LANCEE", Map.of("theme", theme, "total", total));

        try {
            // Compte à rebours commun envoyé par TCP
            for (int n = 3; n >= 1; n--) {
                sync.diffuser(SyncProtocol.COUNTDOWN + " " + n);
                Thread.sleep(1000);
            }

            for (int i = 0; i < total && !arretDemande; i++) {
                poserQuestion(questions.get(i), i + 1, total);
                if (i < total - 1) {
                    Thread.sleep(PAUSE_ENTRE_QUESTIONS_MS);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        synchronized (lock) {
            questionCourante = null;
        }
        List<ScoreEntry> classement = registre.classement();
        jms.publierClassement(classement);
        if (arretDemande) {
            jms.publierEvenement("PARTIE_ARRETEE", Map.of());
            Log.info("JEU", "Partie arrêtée par l'animateur");
        } else {
            Map<String, Object> fin = new LinkedHashMap<>();
            for (int i = 0; i < Math.min(3, classement.size()); i++) {
                fin.put("podium" + i, classement.get(i).getPseudo() + ":" + classement.get(i).getScore());
            }
            jms.publierEvenement("FIN", fin);
            Log.info("JEU", "=== Partie terminée. Vainqueur : "
                    + (classement.isEmpty() ? "-" : classement.get(0).getPseudo()) + " ===");
        }
        etat = Etat.TERMINEE;
    }

    private void poserQuestion(Question q, int index, int total) throws InterruptedException {
        long duree = q.getDureeSecondes() * 1000L;
        synchronized (lock) {
            questionCourante = q;
            indexCourant = index;
            debutQuestion = System.currentTimeMillis();
            finQuestion = debutQuestion + duree;
            reponses.clear();
        }

        // 1. JMS : diffusion de la question
        jms.publierQuestion(q, index, total, finQuestion);

        // 2. TCP : chrono officiel, seconde par seconde
        for (int restant = q.getDureeSecondes(); restant > 0 && !arretDemande; restant--) {
            sync.diffuser(SyncProtocol.TICK + " " + q.getId() + " " + restant);
            if (tousOntRepondu()) {
                Log.info("JEU", "Tous les joueurs ont répondu : on passe à la révélation");
                break;
            }
            attendreSecondeOuToutesReponses();
        }
        sync.diffuser(SyncProtocol.TIMEUP + " " + q.getId());

        // 3. Fin de la question : plus aucune réponse n'est acceptée
        int[] distribution = new int[4];
        int nbReponses;
        synchronized (lock) {
            questionCourante = null;
            for (int choix : reponses.values()) {
                distribution[choix]++;
            }
            nbReponses = reponses.size();
            // Les joueurs connectés qui n'ont pas répondu perdent leur série
            for (String p : registre.pseudosConnectes()) {
                if (!reponses.containsKey(p)) {
                    registre.casserSerie(p);
                }
            }
        }

        // 4. JMS : révélation + statistiques, puis classement
        Map<String, Object> rev = new HashMap<>();
        rev.put("questionId", q.getId());
        rev.put("bonne", q.getBonneReponse());
        rev.put("texteBonne", q.getChoix()[q.getBonneReponse()]);
        rev.put("recues", nbReponses);
        for (int i = 0; i < 4; i++) {
            rev.put("d" + i, distribution[i]);
        }
        jms.publierEvenement("REVELATION", rev);
        jms.publierClassement(registre.classement());
        Log.info("JEU", "Révélation : « " + q.getChoix()[q.getBonneReponse()] + " » - "
                + distribution[q.getBonneReponse()] + "/" + nbReponses + " bonne(s) réponse(s)");
    }

    /** Attend 1 seconde, ou moins si tous les joueurs ont répondu (réveil par notifyAll). */
    private void attendreSecondeOuToutesReponses() throws InterruptedException {
        long limite = System.currentTimeMillis() + 1000;
        synchronized (lock) {
            long reste;
            while ((reste = limite - System.currentTimeMillis()) > 0 && !tousOntReponduSansVerrou()) {
                lock.wait(reste);
            }
        }
    }

    private boolean tousOntRepondu() {
        synchronized (lock) {
            return tousOntReponduSansVerrou();
        }
    }

    private boolean tousOntReponduSansVerrou() {
        List<String> connectes = registre.pseudosConnectes();
        return !connectes.isEmpty() && reponses.keySet().containsAll(connectes);
    }

    // =====================================================================
    //  Réception d'une réponse (thread du MessageListener JMS)
    // =====================================================================

    @Override
    public void reponseRecue(String pseudo, int questionId, int choix) {
        boolean correct;
        int points = 0;
        int bonusSerie = 0;
        synchronized (lock) {
            Question q = questionCourante;
            if (q == null || q.getId() != questionId) {
                Log.info("JMS", "Réponse de " + pseudo + " ignorée (question terminée)");
                return;
            }
            if (!registre.estInscrit(pseudo) || choix < 0 || choix > 3) {
                return;
            }
            if (reponses.containsKey(pseudo)) {
                Log.info("JMS", "Réponse en double de " + pseudo + " ignorée");
                return;
            }
            long maintenant = System.currentTimeMillis();
            if (maintenant > finQuestion + 300) { // petite tolérance réseau
                Log.info("JMS", "Réponse de " + pseudo + " arrivée trop tard");
                return;
            }
            reponses.put(pseudo, choix);
            correct = choix == q.getBonneReponse();
            if (correct) {
                // Bonus de rapidité : proportionnel au temps restant
                double fractionRestante = Math.max(0, (double) (finQuestion - maintenant) / (finQuestion - debutQuestion));
                points = POINTS_BASE + (int) Math.round(BONUS_RAPIDITE_MAX * fractionRestante);
                int serieAvant = registre.getSerie(pseudo);
                bonusSerie = Math.min(BONUS_SERIE_MAX, serieAvant * BONUS_SERIE);
                points += bonusSerie;
                registre.bonneReponse(pseudo, points);
            } else {
                registre.casserSerie(pseudo);
            }
            lock.notifyAll(); // réveille le thread du jeu si tout le monde a répondu
        }
        Log.info("JMS", "Queue " + "quiz.reponses" + " -> " + pseudo + " a choisi " + (choix + 1)
                + (correct ? " (correct, +" + points + ")" : " (faux)"));

        // Résultat personnel (Topic + sélecteur sur le pseudo)
        jms.publierResultat(pseudo, questionId, correct, points, bonusSerie,
                registre.getScore(pseudo), registre.getSerie(pseudo));

        // Progression des réponses, pour l'écran de l'animateur
        int recues;
        synchronized (lock) {
            recues = reponses.size();
        }
        jms.publierEvenement("REPONSES", Map.of("questionId", questionId,
                "recues", recues, "attendues", registre.nbConnectes()));
    }

    // =====================================================================
    //  Événements TCP (threads des sessions)
    // =====================================================================

    @Override
    public void joueurConnecte(String pseudo) {
        jms.publierEvenement("JOUEUR_REJOINT", Map.of("pseudo", pseudo, "connectes", registre.nbConnectes()));
        jms.publierClassement(registre.classement());
    }

    @Override
    public void joueurDeconnecte(String pseudo) {
        jms.publierEvenement("JOUEUR_PARTI", Map.of("pseudo", pseudo, "connectes", registre.nbConnectes()));
        jms.publierClassement(registre.classement());
        synchronized (lock) {
            lock.notifyAll(); // un joueur en moins : peut-être que tous les autres ont répondu
        }
    }

    @Override
    public void joueurPret(String pseudo) {
        jms.publierEvenement("JOUEUR_PRET", Map.of("pseudo", pseudo,
                "prets", registre.nbPrets(), "connectes", registre.nbConnectes()));
    }
}
