package quizlive.common;

import java.io.Serializable;
import java.util.Arrays;

/**
 * Une question à choix multiples (4 propositions).
 * Serializable : elle circule entre le serveur et l'animateur par RMI.
 */
public class Question implements Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private final String theme;
    private final String enonce;
    private final String[] choix;
    private final int bonneReponse;     // indice 0..3
    private final int dureeSecondes;

    public Question(String theme, String enonce, String[] choix, int bonneReponse, int dureeSecondes) {
        if (enonce == null || enonce.isBlank()) {
            throw new IllegalArgumentException("L'énoncé est obligatoire.");
        }
        if (choix == null || choix.length != 4) {
            throw new IllegalArgumentException("Une question doit avoir exactement 4 propositions.");
        }
        for (String c : choix) {
            if (c == null || c.isBlank()) {
                throw new IllegalArgumentException("Les 4 propositions doivent être remplies.");
            }
        }
        if (bonneReponse < 0 || bonneReponse > 3) {
            throw new IllegalArgumentException("La bonne réponse doit être entre 1 et 4.");
        }
        if (dureeSecondes < 5 || dureeSecondes > 120) {
            throw new IllegalArgumentException("La durée doit être entre 5 et 120 secondes.");
        }
        this.theme = theme == null || theme.isBlank() ? "Général" : theme.trim();
        this.enonce = enonce.trim();
        this.choix = Arrays.copyOf(choix, 4);
        this.bonneReponse = bonneReponse;
        this.dureeSecondes = dureeSecondes;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getTheme() { return theme; }
    public String getEnonce() { return enonce; }
    public String[] getChoix() { return Arrays.copyOf(choix, 4); }
    public int getBonneReponse() { return bonneReponse; }
    public int getDureeSecondes() { return dureeSecondes; }

    @Override
    public String toString() {
        return "#" + id + " [" + theme + "] " + enonce;
    }
}
