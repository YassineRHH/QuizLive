package quizlive.common;

import java.io.Serializable;

/** Une ligne du classement (renvoyée par RMI et affichée par les clients). */
public class ScoreEntry implements Serializable {

    private static final long serialVersionUID = 1L;

    private final int rang;
    private final String pseudo;
    private final int score;
    private final int bonnesReponses;
    private final int serie;          // nombre de bonnes réponses d'affilée
    private final boolean connecte;

    public ScoreEntry(int rang, String pseudo, int score, int bonnesReponses, int serie, boolean connecte) {
        this.rang = rang;
        this.pseudo = pseudo;
        this.score = score;
        this.bonnesReponses = bonnesReponses;
        this.serie = serie;
        this.connecte = connecte;
    }

    public int getRang() { return rang; }
    public String getPseudo() { return pseudo; }
    public int getScore() { return score; }
    public int getBonnesReponses() { return bonnesReponses; }
    public int getSerie() { return serie; }
    public boolean isConnecte() { return connecte; }

    /** Format compact utilisé dans les messages JMS : pseudo:score:bonnes:serie:connecte */
    public String encoder() {
        return pseudo + ":" + score + ":" + bonnesReponses + ":" + serie + ":" + (connecte ? 1 : 0);
    }

    public static ScoreEntry decoder(int rang, String s) {
        String[] p = s.split(":");
        return new ScoreEntry(rang, p[0], Integer.parseInt(p[1]), Integer.parseInt(p[2]),
                Integer.parseInt(p[3]), "1".equals(p[4]));
    }

    @Override
    public String toString() {
        return rang + ". " + pseudo + " - " + score + " pts";
    }
}
