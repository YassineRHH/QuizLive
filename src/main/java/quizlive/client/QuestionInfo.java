package quizlive.client;

/** Question telle qu'elle est reçue par JMS (Topic quiz.questions). */
public class QuestionInfo {

    public final int id;
    public final int index;
    public final int total;
    public final String theme;
    public final String enonce;
    public final String[] choix;
    public final int duree;
    public final long finAt;

    public QuestionInfo(int id, int index, int total, String theme, String enonce,
                        String[] choix, int duree, long finAt) {
        this.id = id;
        this.index = index;
        this.total = total;
        this.theme = theme;
        this.enonce = enonce;
        this.choix = choix;
        this.duree = duree;
        this.finAt = finAt;
    }
}
