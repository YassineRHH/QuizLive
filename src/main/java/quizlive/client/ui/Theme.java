package quizlive.client.ui;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.UIManager;
import javax.swing.border.Border;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.List;

/** Couleurs, polices et petits utilitaires communs aux interfaces QuizLive. */
public final class Theme {

    private Theme() { }

    // --- Couleurs : style "plateau télé" (bleu nuit + or) ---
    /** Dégradé radial du fond : bleu lumineux en haut (projecteur), presque noir en bas. */
    public static final Color FOND_HAUT = new Color(0x1F4BA8);
    public static final Color FOND = new Color(0x0A1A45);
    public static final Color FOND_BAS = new Color(0x040B22);
    public static final Color SURFACE = new Color(0x081638);
    public static final Color SURFACE_2 = new Color(0x0E2257);
    public static final Color CHAMP = new Color(0x06112E);
    public static final Color BORDURE = new Color(0x2B4A99);
    public static final Color TEXTE = new Color(0xF2F5FF);
    public static final Color TEXTE_DOUX = new Color(0x9DB8FF);
    /** Or : couleur principale des actions et de la sélection. */
    public static final Color ACCENT = new Color(0xE0A100);
    public static final Color OR = new Color(0xFFD966);
    public static final Color OR_CLAIR = new Color(0xFFF3B0);
    public static final Color OR_FONCE = new Color(0xB87800);
    public static final Color TEXTE_SUR_OR = new Color(0x1A1200);
    public static final Color SUCCES = new Color(0x4ADE80);
    public static final Color ERREUR = new Color(0xFF5A5F);
    public static final Color ARGENT = new Color(0xC9CEDB);
    public static final Color BRONZE = new Color(0xD98B4E);
    /** Cadres hexagonaux : dégradé bleu du haut vers le bas. */
    public static final Color HEX_HAUT = new Color(0x14306F);
    public static final Color HEX_BAS = new Color(0x0B1C4A);

    // --- Couleurs et lettres des 4 réponses (comme au jeu télévisé : A, B, C, D) ---
    public static final Color[] COULEURS_REPONSES = {
            new Color(0xE5484D), new Color(0x3E7BFA), new Color(0xE9A23B), new Color(0x30A46C)
    };
    public static final String[] SYMBOLES = {"A", "B", "C", "D"};

    // --- Couleurs des technologies (barre d'état, journal) ---
    public static final Color C_RMI = new Color(0x4FC3F7);
    public static final Color C_JMS = new Color(0xFF8A65);
    public static final Color C_TCP = new Color(0x81C784);

    private static final String FAMILLE = choisirPolice();

    private static String choisirPolice() {
        List<String> dispo = Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for (String f : new String[]{"Segoe UI", "Inter", "Roboto", "Helvetica Neue", "DejaVu Sans"}) {
            if (dispo.contains(f)) {
                return f;
            }
        }
        return Font.SANS_SERIF;
    }

    public static Font police(float taille, boolean gras) {
        return new Font(FAMILLE, gras ? Font.BOLD : Font.PLAIN, Math.round(taille));
    }

    /** Police logique "Dialog" : elle sait afficher les symboles ▲ ◆ ● ■ ✓ ★ sur tous les systèmes. */
    public static Font symboles(float taille) {
        return new Font(Font.DIALOG, Font.BOLD, Math.round(taille));
    }

    /** Réglages globaux de Swing, à appeler avant de créer les fenêtres. */
    public static void installer() {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        UIManager.put("Panel.background", FOND);
        UIManager.put("OptionPane.background", SURFACE);
        UIManager.put("OptionPane.messageForeground", TEXTE);
        UIManager.put("ToolTip.background", SURFACE_2);
        UIManager.put("ToolTip.foreground", TEXTE);
        UIManager.put("ScrollBar.width", 10);
    }

    public static JLabel label(String texte, float taille, boolean gras, Color couleur) {
        JLabel l = new JLabel(texte);
        l.setFont(police(taille, gras));
        l.setForeground(couleur);
        return l;
    }

    public static JTextField champ(String valeur) {
        JTextField f = new JTextField(valeur);
        styliserChamp(f);
        return f;
    }

    public static void styliserChamp(JComponent f) {
        f.setFont(police(15, false));
        f.setForeground(TEXTE);
        f.setBackground(CHAMP);
        if (f instanceof JTextField) {
            ((JTextField) f).setCaretColor(TEXTE);
        }
        f.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDURE, 1, true),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
    }

    public static void styliserCombo(javax.swing.JComboBox<?> combo) {
        combo.setFont(police(14, false));
        combo.setBackground(CHAMP);
        combo.setForeground(TEXTE);
        combo.setBorder(BorderFactory.createLineBorder(BORDURE, 1, true));
        combo.setRenderer(new javax.swing.DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> list, Object value,
                                                                   int index, boolean selected, boolean focus) {
                JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
                l.setBorder(marge(6, 8, 6, 8));
                l.setBackground(selected ? ACCENT : CHAMP);
                l.setForeground(selected ? TEXTE_SUR_OR : TEXTE);
                list.setBackground(CHAMP);
                return l;
            }
        });
    }

    public static void styliserSpinner(javax.swing.JSpinner spinner) {
        spinner.setBorder(BorderFactory.createLineBorder(BORDURE, 1, true));
        JComponent editeur = spinner.getEditor();
        if (editeur instanceof javax.swing.JSpinner.DefaultEditor) {
            JTextField f = ((javax.swing.JSpinner.DefaultEditor) editeur).getTextField();
            f.setFont(police(14, false));
            f.setBackground(CHAMP);
            f.setForeground(TEXTE);
            f.setCaretColor(TEXTE);
            f.setBorder(marge(6, 8, 6, 8));
        }
    }

    public static Border marge(int h, int g, int b, int d) {
        return BorderFactory.createEmptyBorder(h, g, b, d);
    }

    /** Couleur de texte lisible sur un fond donné (foncé sur fond clair, blanc sinon). */
    public static Color texteSur(Color fond) {
        double lum = 0.299 * fond.getRed() + 0.587 * fond.getGreen() + 0.114 * fond.getBlue();
        return lum > 150 ? TEXTE_SUR_OR : Color.WHITE;
    }

    /** Éclaircit (facteur > 1) ou assombrit (facteur < 1) une couleur. */
    public static Color nuance(Color c, float facteur) {
        int r = Math.min(255, Math.round(c.getRed() * facteur));
        int g = Math.min(255, Math.round(c.getGreen() * facteur));
        int b = Math.min(255, Math.round(c.getBlue() * facteur));
        return new Color(r, g, b, c.getAlpha());
    }

    public static String html(String texte, int largeur, String alignement) {
        String t = texte.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return "<html><div style='width:" + largeur + "px;text-align:" + alignement + "'>" + t + "</div></html>";
    }
}
