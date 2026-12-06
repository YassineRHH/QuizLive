package quizlive.client;

import quizlive.common.ScoreEntry;

import java.util.List;
import java.util.Map;

/**
 * Événements reçus du serveur, quelle que soit la technologie qui les transporte.
 * Les méthodes ont une implémentation vide par défaut : chaque écran ne
 * redéfinit que ce qui l'intéresse.
 *
 * Attention : ces méthodes sont appelées par les threads réseau (JMS, TCP).
 * Une interface Swing doit repasser sur l'EDT (SwingUtilities.invokeLater).
 */
public interface QuizListener {

    // --- JMS ---
    default void question(QuestionInfo q) { }
    default void resultat(int questionId, boolean correct, int points, int bonusSerie, int score, int serie) { }
    default void revelation(int questionId, int bonne, String texteBonne, int[] distribution, int recues) { }
    default void classement(List<ScoreEntry> classement) { }
    default void chat(String pseudo, String texte, boolean reaction) { }
    default void evenement(String type, Map<String, Object> donnees) { }

    // --- TCP ---
    default void lobby(int prets, int connectes) { }
    default void compteARebours(int n) { }
    default void tick(int questionId, int secondesRestantes) { }
    default void tempsEcoule(int questionId) { }
    default void latence(long ms) { }

    // --- Erreurs ---
    default void connexionPerdue(String technologie, String message) { }
}
