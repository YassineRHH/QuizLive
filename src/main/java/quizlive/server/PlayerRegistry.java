package quizlive.server;

import quizlive.common.ScoreEntry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Registre des joueurs et de leurs scores.
 *
 * C'est une ressource partagée par plusieurs threads :
 *  - les threads RMI (inscription, consultation du classement),
 *  - les threads TCP (connexion / déconnexion),
 *  - le thread JMS qui reçoit les réponses (mise à jour des scores).
 * Toutes les méthodes sont donc synchronized.
 */
public class PlayerRegistry {

    /** État d'un joueur côté serveur. */
    static final class Joueur {
        final String pseudo;
        int score;
        int bonnesReponses;
        int serie;
        boolean connecte;
        boolean pret;

        Joueur(String pseudo) {
            this.pseudo = pseudo;
        }
    }

    private final Map<String, Joueur> joueurs = new LinkedHashMap<>();

    /** Vérifie le format du pseudo. Renvoie null s'il est valide, sinon le message d'erreur. */
    public static String validerPseudo(String pseudo) {
        if (pseudo == null || pseudo.isBlank()) {
            return "Le pseudo est obligatoire.";
        }
        if (!pseudo.matches("[\\p{L}0-9_\\-]{2,15}")) {
            return "Pseudo invalide : 2 à 15 caractères (lettres, chiffres, _ ou -).";
        }
        return null;
    }

    /**
     * Inscrit un joueur. Un pseudo déjà inscrit mais déconnecté peut être repris
     * (le joueur revient après une coupure et garde son score).
     */
    public synchronized boolean inscrire(String pseudo) {
        Joueur j = joueurs.get(pseudo);
        if (j == null) {
            joueurs.put(pseudo, new Joueur(pseudo));
            return true;
        }
        return !j.connecte;
    }

    public synchronized boolean estInscrit(String pseudo) {
        return joueurs.containsKey(pseudo);
    }

    public synchronized boolean estConnecte(String pseudo) {
        Joueur j = joueurs.get(pseudo);
        return j != null && j.connecte;
    }

    public synchronized void setConnecte(String pseudo, boolean connecte) {
        Joueur j = joueurs.get(pseudo);
        if (j != null) {
            j.connecte = connecte;
            if (!connecte) {
                j.pret = false;
            }
        }
    }

    public synchronized void setPret(String pseudo) {
        Joueur j = joueurs.get(pseudo);
        if (j != null) {
            j.pret = true;
        }
    }

    public synchronized int nbConnectes() {
        return (int) joueurs.values().stream().filter(j -> j.connecte).count();
    }

    public synchronized int nbPrets() {
        return (int) joueurs.values().stream().filter(j -> j.connecte && j.pret).count();
    }

    /** Bonne réponse : ajoute les points et prolonge la série. Renvoie la nouvelle série. */
    public synchronized int bonneReponse(String pseudo, int points) {
        Joueur j = joueurs.get(pseudo);
        j.score += points;
        j.bonnesReponses++;
        j.serie++;
        return j.serie;
    }

    /** Mauvaise réponse ou absence de réponse : la série est remise à zéro. */
    public synchronized void casserSerie(String pseudo) {
        Joueur j = joueurs.get(pseudo);
        if (j != null) {
            j.serie = 0;
        }
    }

    public synchronized int getScore(String pseudo) {
        Joueur j = joueurs.get(pseudo);
        return j == null ? 0 : j.score;
    }

    public synchronized int getSerie(String pseudo) {
        Joueur j = joueurs.get(pseudo);
        return j == null ? 0 : j.serie;
    }

    public synchronized List<String> pseudosConnectes() {
        List<String> res = new ArrayList<>();
        joueurs.values().stream().filter(j -> j.connecte).forEach(j -> res.add(j.pseudo));
        return res;
    }

    public synchronized void reinitialiserScores() {
        for (Joueur j : joueurs.values()) {
            j.score = 0;
            j.bonnesReponses = 0;
            j.serie = 0;
            j.pret = false;
        }
        // On oublie les joueurs qui ne sont plus connectés
        joueurs.values().removeIf(j -> !j.connecte);
    }

    /** Classement trié par score décroissant (en cas d'égalité : bonnes réponses, puis pseudo). */
    public synchronized List<ScoreEntry> classement() {
        List<Joueur> tri = new ArrayList<>(joueurs.values());
        tri.sort(Comparator.comparingInt((Joueur j) -> -j.score)
                .thenComparingInt(j -> -j.bonnesReponses)
                .thenComparing(j -> j.pseudo));
        List<ScoreEntry> res = new ArrayList<>();
        int rang = 0;
        for (Joueur j : tri) {
            rang++;
            res.add(new ScoreEntry(rang, j.pseudo, j.score, j.bonnesReponses, j.serie, j.connecte));
        }
        return res;
    }
}
