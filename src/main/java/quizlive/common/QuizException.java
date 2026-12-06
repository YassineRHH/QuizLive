package quizlive.common;

/**
 * Erreur métier renvoyée au client par le service RMI
 * (pseudo déjà pris, code animateur invalide, partie déjà en cours...).
 */
public class QuizException extends Exception {

    private static final long serialVersionUID = 1L;

    public QuizException(String message) {
        super(message);
    }
}
