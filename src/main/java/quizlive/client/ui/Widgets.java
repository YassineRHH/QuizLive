package quizlive.client.ui;

import quizlive.common.ScoreEntry;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.SwingConstants;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.LinearGradientPaint;
import java.awt.Polygon;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.Point2D;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Composants graphiques réutilisables, dessinés à la main avec Graphics2D.
 * Style « plateau de jeu télévisé » : fond bleu nuit avec un projecteur,
 * cadres hexagonaux bordés d'or, chrono circulaire, sélection dorée.
 */
public final class Widgets {

    private Widgets() { }

    static void lisser(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    /** Hexagone allongé (pointes à gauche et à droite), comme les cadres d'un jeu télévisé. */
    static Polygon hexagone(int x, int y, int w, int h, int pointe) {
        Polygon p = new Polygon();
        p.addPoint(x + pointe, y);
        p.addPoint(x + w - pointe, y);
        p.addPoint(x + w, y + h / 2);
        p.addPoint(x + w - pointe, y + h);
        p.addPoint(x + pointe, y + h);
        p.addPoint(x, y + h / 2);
        return p;
    }

    /** Dégradé doré horizontal (bordures) : transparent aux pointes, brillant au centre. */
    static LinearGradientPaint orHorizontal(int x, int w) {
        return new LinearGradientPaint(x, 0, x + w, 0,
                new float[]{0f, 0.08f, 0.5f, 0.92f, 1f},
                new Color[]{Theme.OR_FONCE, Theme.ACCENT, Theme.OR_CLAIR, Theme.ACCENT, Theme.OR_FONCE});
    }

    // =====================================================================
    //  Fond de fenêtre : dégradé radial (projecteur en haut)
    // =====================================================================

    public static class Fond extends JPanel {
        public Fond(LayoutManager layout) {
            super(layout);
            setOpaque(true);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            int w = getWidth();
            int h = getHeight();
            float rayon = Math.max(w, h) * 0.95f;
            g.setPaint(new RadialGradientPaint(new Point2D.Float(w / 2f, -h * 0.05f), rayon,
                    new float[]{0f, 0.45f, 1f}, new Color[]{Theme.FOND_HAUT, Theme.FOND, Theme.FOND_BAS}));
            g.fillRect(0, 0, w, h);
            g.dispose();
        }
    }

    /** Bandeau semi-transparent (en-tête, barre d'état) posé sur le fond. */
    public static class Bandeau extends JPanel {
        private final boolean bas;

        public Bandeau(LayoutManager layout, boolean bas) {
            super(layout);
            this.bas = bas;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            if (bas) {
                g.setColor(new Color(0, 0, 0, 110));
                g.fillRect(0, 0, getWidth(), getHeight());
            } else {
                g.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 110), 0, getHeight(), new Color(0, 0, 0, 0)));
                g.fillRect(0, 0, getWidth(), getHeight());
            }
            g.dispose();
            super.paintComponent(g0);
        }
    }

    // =====================================================================
    //  Logo doré
    // =====================================================================

    public static class Logo extends JComponent {
        private final Font police;

        public Logo(float taille) {
            police = Theme.police(taille, true);
            FontMetrics fm = getFontMetrics(police);
            setPreferredSize(new Dimension(fm.stringWidth("QUIZLIVE") + 12, fm.getHeight() + 4));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            lisser(g);
            g.setFont(police);
            FontMetrics fm = g.getFontMetrics();
            int y = (getHeight() + fm.getAscent() - fm.getDescent()) / 2;
            int x = (getWidth() - fm.stringWidth("QUIZLIVE")) / 2;
            g.setPaint(new GradientPaint(0, y - fm.getAscent(), Theme.OR_CLAIR, 0, y, Theme.ACCENT));
            g.drawString("QUIZLIVE", x, y);
            g.dispose();
        }
    }

    /** Pastille arrondie bordée d'or (pseudo, rang, score dans l'en-tête). */
    public static class Pastille extends JLabel {
        public Pastille(String texte) {
            super(texte, SwingConstants.CENTER);
            setFont(Theme.police(14, true));
            setForeground(Theme.OR);
            setBorder(Theme.marge(5, 14, 5, 14));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            if (getText() != null && !getText().isBlank()) {
                Graphics2D g = (Graphics2D) g0.create();
                lisser(g);
                g.setColor(new Color(0, 0, 0, 60));
                g.fillRoundRect(1, 1, getWidth() - 3, getHeight() - 3, getHeight(), getHeight());
                g.setColor(Theme.ACCENT);
                g.setStroke(new BasicStroke(1.4f));
                g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, getHeight(), getHeight());
                g.dispose();
            }
            super.paintComponent(g0);
        }
    }

    // =====================================================================
    //  Bouton : arrondi (actions) ou hexagonal doré (réponses)
    // =====================================================================

    public static class Bouton extends JButton {
        private Color couleur;
        private Color remplissage;     // couleur imposée à un bouton de réponse (révélation)
        private boolean survol;
        private boolean selectionne;
        private String lettre;         // non null = bouton de réponse hexagonal
        private boolean attenue;       // réponse verrouillée : grisée sans être "disabled"

        public Bouton(String texte, Color couleur) {
            super(texte);
            this.couleur = couleur;
            setFont(Theme.police(15, true));
            setForeground(Theme.texteSur(couleur));
            setFocusPainted(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(Theme.marge(10, 18, 10, 18));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    survol = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    survol = false;
                    repaint();
                }
            });
        }

        /** Transforme le bouton en réponse de jeu télévisé : cadre hexagonal doré + lettre (A, B, C, D). */
        public Bouton reponse(String lettre) {
            this.lettre = lettre;
            setHorizontalAlignment(SwingConstants.LEFT);
            setBorder(Theme.marge(10, 86, 10, 40));
            setFont(Theme.police(18, true));
            return this;
        }

        /** Pour une réponse : couleur de remplissage imposée (null = bleu par défaut). */
        public void setCouleur(Color c) {
            if (lettre != null) {
                remplissage = c;
            } else {
                couleur = c;
                setForeground(Theme.texteSur(c));
            }
            repaint();
        }

        public void setSelectionne(boolean s) {
            selectionne = s;
            repaint();
        }

        /**
         * Verrouille / déverrouille une réponse. On n'utilise pas setEnabled(false) :
         * Swing peindrait alors le texte en gris, même sur la réponse dorée choisie.
         */
        public void setAttenue(boolean a) {
            attenue = a;
            setCursor(Cursor.getPredefinedCursor(a ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
            repaint();
        }

        public boolean isAttenue() {
            return attenue;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            lisser(g);
            if (lettre != null) {
                peindreReponse(g);
            } else {
                peindreAction(g);
            }
            g.dispose();
            super.paintComponent(g0);
        }

        private void peindreAction(Graphics2D g) {
            Color c = couleur;
            if (!isEnabled()) {
                c = Theme.nuance(couleur, 0.5f);
            } else if (survol) {
                c = Theme.nuance(couleur, 1.12f);
            }
            int w = getWidth();
            int h = getHeight();
            g.setPaint(new GradientPaint(0, 0, Theme.nuance(c, 1.08f), 0, h, Theme.nuance(c, 0.88f)));
            g.fillRoundRect(0, 0, w, h, 12, 12);
            if (c.equals(Theme.SURFACE_2) || Theme.texteSur(c) == Color.WHITE && c.getBlue() > c.getRed()) {
                g.setColor(Theme.BORDURE);
                g.drawRoundRect(0, 0, w - 1, h - 1, 12, 12);
            }
            setForeground(isEnabled() ? Theme.texteSur(c) : new Color(255, 255, 255, 120));
        }

        private void peindreReponse(Graphics2D g) {
            int w = getWidth();
            int h = getHeight();
            int pointe = Math.min(30, h / 2);
            boolean or = selectionne && remplissage == null;
            // 1. Bordure dorée (hexagone extérieur)
            g.setPaint(orHorizontal(0, w));
            g.fillPolygon(hexagone(0, 0, w, h, pointe));
            // 2. Intérieur
            Polygon interieur = hexagone(3, 3, w - 6, h - 6, pointe - 2);
            if (remplissage != null) {
                g.setPaint(new GradientPaint(0, 0, Theme.nuance(remplissage, 1.1f), 0, h, Theme.nuance(remplissage, 0.75f)));
            } else if (or) {
                g.setPaint(new GradientPaint(0, 0, new Color(0xF2A900), 0, h, Theme.OR_FONCE));
            } else {
                Color haut = survol && !attenue ? Theme.nuance(Theme.HEX_HAUT, 1.35f) : Theme.HEX_HAUT;
                g.setPaint(new GradientPaint(0, 0, haut, 0, h, Theme.HEX_BAS));
            }
            g.fillPolygon(interieur);
            if (attenue && !selectionne && remplissage == null) {
                g.setColor(new Color(4, 11, 34, 120));
                g.fillPolygon(interieur);
            }
            // 3. Lettre "A:" en or (ou foncée sur fond doré)
            Color clair = Theme.texteSur(remplissage != null ? remplissage : or ? Theme.ACCENT : Theme.HEX_BAS);
            g.setFont(Theme.police(19, true));
            FontMetrics fm = g.getFontMetrics();
            g.setColor(or || clair != Color.WHITE ? Theme.TEXTE_SUR_OR : Theme.OR);
            g.drawString(lettre + ":", pointe + 26, (h + fm.getAscent() - fm.getDescent()) / 2);
            setForeground(or || clair != Color.WHITE ? Theme.TEXTE_SUR_OR
                    : !attenue || selectionne || remplissage != null ? Color.WHITE : new Color(255, 255, 255, 140));
        }
    }

    // =====================================================================
    //  Cadre hexagonal doré (énoncé de la question)
    // =====================================================================

    public static class CadreHex extends JPanel {
        public CadreHex(LayoutManager layout) {
            super(layout);
            setOpaque(false);
            setBorder(Theme.marge(26, 80, 26, 80));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            lisser(g);
            int w = getWidth();
            int h = getHeight();
            int pointe = Math.min(46, h / 3);
            // Ligne dorée horizontale qui traverse (comme sur un plateau télé)
            g.setPaint(orHorizontal(0, w));
            g.fillRect(0, h / 2 - 1, w, 3);
            int marge = 18;
            g.setPaint(orHorizontal(marge, w - 2 * marge));
            g.fillPolygon(hexagone(marge, 0, w - 2 * marge, h, pointe));
            g.setPaint(new GradientPaint(0, 0, Theme.HEX_HAUT, 0, h, Theme.HEX_BAS));
            g.fillPolygon(hexagone(marge + 3, 3, w - 2 * marge - 6, h - 6, pointe - 2));
            g.dispose();
            super.paintComponent(g0);
        }
    }

    // =====================================================================
    //  Carte : panneau sombre à coins arrondis
    // =====================================================================

    public static class Carte extends JPanel {
        private final Color fond;

        public Carte(LayoutManager layout, Color fond) {
            super(layout);
            this.fond = fond;
            setOpaque(false);
            setBorder(Theme.marge(16, 18, 16, 18));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            lisser(g);
            g.setColor(new Color(fond.getRed(), fond.getGreen(), fond.getBlue(), 205));
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 16, 16);
            g.setColor(Theme.BORDURE);
            g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 16, 16);
            g.dispose();
            super.paintComponent(g0);
        }
    }

    public static JLabel titreSection(String texte) {
        JLabel l = Theme.label(texte.toUpperCase(), 12, true, Theme.OR);
        l.setBorder(Theme.marge(0, 2, 10, 0));
        return l;
    }

    // =====================================================================
    //  Chrono circulaire
    // =====================================================================

    public static class BarreTemps extends JComponent {
        private double fraction = 1;
        private int secondes;

        public BarreTemps() {
            setPreferredSize(new Dimension(92, 92));
        }

        public void maj(int secondesRestantes, int total) {
            secondes = secondesRestantes;
            fraction = total <= 0 ? 0 : Math.max(0, Math.min(1, (double) secondesRestantes / total));
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            lisser(g);
            int d = Math.min(getWidth(), getHeight()) - 6;
            int x = (getWidth() - d) / 2;
            int y = (getHeight() - d) / 2;
            g.setColor(new Color(255, 255, 255, 30));
            g.setStroke(new BasicStroke(8f));
            g.drawOval(x + 4, y + 4, d - 8, d - 8);
            Color c = fraction > 0.25 ? Theme.OR : Theme.ERREUR;
            g.setColor(c);
            g.setStroke(new BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Arc2D.Double(x + 4, y + 4, d - 8, d - 8, 90, -360 * fraction, Arc2D.OPEN));
            g.setFont(Theme.police(d * 0.36f, true));
            FontMetrics fm = g.getFontMetrics();
            String s = String.valueOf(secondes);
            g.drawString(s, getWidth() / 2 - fm.stringWidth(s) / 2, getHeight() / 2 + (fm.getAscent() - fm.getDescent()) / 2);
            g.dispose();
        }
    }

    // =====================================================================
    //  Graphique de répartition des réponses
    // =====================================================================

    public static class Repartition extends JComponent {
        private int[] valeurs = new int[4];
        private int bonne = -1;

        public Repartition() {
            setPreferredSize(new Dimension(360, 170));
        }

        public void maj(int[] valeurs, int bonne) {
            this.valeurs = valeurs.clone();
            this.bonne = bonne;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            lisser(g);
            int max = 1;
            for (int v : valeurs) {
                max = Math.max(max, v);
            }
            int n = 4;
            int espace = 22;
            int largeur = Math.min(64, (getWidth() - espace * (n + 1)) / n);
            int total = n * largeur + (n - 1) * espace;
            int x0 = (getWidth() - total) / 2;
            int bas = getHeight() - 30;
            int hauteurMax = bas - 26;
            for (int i = 0; i < n; i++) {
                int x = x0 + i * (largeur + espace);
                int h = Math.max(6, (int) ((double) valeurs[i] / max * hauteurMax));
                if (i == bonne) {
                    g.setPaint(new GradientPaint(0, bas - h, Theme.OR, 0, bas, Theme.OR_FONCE));
                } else {
                    g.setPaint(new GradientPaint(0, bas - h, Theme.BORDURE, 0, bas, Theme.HEX_BAS));
                }
                g.fillRoundRect(x, bas - h, largeur, h, 8, 8);
                g.setFont(Theme.police(15, true));
                g.setColor(Theme.TEXTE);
                String v = String.valueOf(valeurs[i]);
                FontMetrics fm = g.getFontMetrics();
                g.drawString(v, x + (largeur - fm.stringWidth(v)) / 2, bas - h - 6);
                String lib = Theme.SYMBOLES[i] + (i == bonne ? " ✓" : "");
                g.setFont(Theme.symboles(15));
                fm = g.getFontMetrics();
                g.setColor(i == bonne ? Theme.OR : Theme.TEXTE_DOUX);
                g.drawString(lib, x + (largeur - fm.stringWidth(lib)) / 2, bas + 20);
            }
            g.dispose();
        }
    }

    // =====================================================================
    //  Classement
    // =====================================================================

    public static class Classement extends JPanel {
        private final JPanel lignes = new JPanel();
        private String moi;

        public Classement(String moi) {
            super(new BorderLayout());
            this.moi = moi;
            setOpaque(false);
            lignes.setLayout(new BoxLayout(lignes, BoxLayout.Y_AXIS));
            lignes.setOpaque(false);
            JScrollPane sp = new JScrollPane(lignes);
            sp.setBorder(null);
            sp.setOpaque(false);
            sp.getViewport().setOpaque(false);
            add(sp, BorderLayout.CENTER);
        }

        public void setMoi(String moi) {
            this.moi = moi;
        }

        public void maj(List<ScoreEntry> classement) {
            lignes.removeAll();
            if (classement.isEmpty()) {
                lignes.add(Theme.label("Aucun joueur pour l'instant", 13, false, Theme.TEXTE_DOUX));
            }
            for (ScoreEntry e : classement) {
                lignes.add(new Ligne(e, e.getPseudo().equals(moi)));
            }
            lignes.revalidate();
            lignes.repaint();
        }

        private static final class Ligne extends JComponent {
            private final ScoreEntry e;
            private final boolean moi;

            Ligne(ScoreEntry e, boolean moi) {
                this.e = e;
                this.moi = moi;
                setPreferredSize(new Dimension(240, 36));
                setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
                setAlignmentX(LEFT_ALIGNMENT);
            }

            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                lisser(g);
                int w = getWidth();
                if (moi) {
                    g.setPaint(new GradientPaint(0, 0, new Color(0xF2A900), w, 0, Theme.OR_FONCE));
                    g.fillRoundRect(0, 2, w, 30, 10, 10);
                }
                Color texte = moi ? Theme.TEXTE_SUR_OR : e.isConnecte() ? Theme.TEXTE : Theme.TEXTE_DOUX;
                g.setFont(Theme.police(14, true));
                g.setColor(moi ? Theme.TEXTE_SUR_OR : e.getRang() <= 3 ? Theme.OR : Theme.TEXTE_DOUX);
                g.drawString(String.valueOf(e.getRang()), 12, 22);
                // Point vert = connecté (session TCP active)
                g.setColor(e.isConnecte() ? Theme.SUCCES : Theme.TEXTE_DOUX);
                g.fillOval(34, 14, 7, 7);
                g.setColor(texte);
                g.drawString(e.getPseudo(), 48, 22);
                if (e.getSerie() >= 2) {
                    int x = 48 + g.getFontMetrics().stringWidth(e.getPseudo()) + 8;
                    g.setFont(Theme.symboles(12));
                    g.setColor(moi ? Theme.TEXTE_SUR_OR : Theme.OR);
                    g.drawString("★" + e.getSerie(), x, 22);
                }
                g.setFont(Theme.police(14, true));
                String s = e.getScore() + " pts";
                g.setColor(texte);
                g.drawString(s, w - 12 - g.getFontMetrics().stringWidth(s), 22);
                g.dispose();
            }
        }
    }

    // =====================================================================
    //  Journal / chat (texte coloré)
    // =====================================================================

    public static class Journal extends JPanel {
        private final JTextPane zone = new JTextPane();
        private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("HH:mm:ss");

        public Journal() {
            super(new BorderLayout());
            setOpaque(false);
            zone.setEditable(false);
            zone.setBackground(Theme.CHAMP);
            zone.setBorder(Theme.marge(8, 10, 8, 10));
            JScrollPane sp = new JScrollPane(zone);
            sp.setBorder(BorderFactory.createLineBorder(Theme.BORDURE));
            add(sp, BorderLayout.CENTER);
        }

        /** Ajoute une ligne : [étiquette colorée] texte. */
        public void ajouter(String etiquette, Color couleurEtiquette, String texte) {
            StyledDocument doc = zone.getStyledDocument();
            try {
                SimpleAttributeSet heure = attributs(Theme.TEXTE_DOUX, false, 11);
                SimpleAttributeSet tag = attributs(couleurEtiquette, true, 13);
                SimpleAttributeSet corps = attributs(Theme.TEXTE, false, 13);
                if (doc.getLength() > 0) {
                    doc.insertString(doc.getLength(), "\n", corps);
                }
                doc.insertString(doc.getLength(), LocalTime.now().format(HEURE) + "  ", heure);
                if (etiquette != null) {
                    doc.insertString(doc.getLength(), etiquette + "  ", tag);
                }
                doc.insertString(doc.getLength(), texte, corps);
                zone.setCaretPosition(doc.getLength());
            } catch (BadLocationException ignored) {
                // impossible
            }
        }

        private static SimpleAttributeSet attributs(Color c, boolean gras, int taille) {
            SimpleAttributeSet a = new SimpleAttributeSet();
            StyleConstants.setForeground(a, c);
            StyleConstants.setBold(a, gras);
            StyleConstants.setFontFamily(a, Theme.police(13, false).getFamily());
            StyleConstants.setFontSize(a, taille);
            return a;
        }
    }

    /** Zone de chat : journal + champ de saisie + réactions rapides. */
    public static JPanel chat(Journal journal, Consumer<String> envoyerMessage, Consumer<String> envoyerReaction) {
        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.setOpaque(false);
        p.add(journal, BorderLayout.CENTER);

        JPanel bas = new JPanel(new BorderLayout(0, 6));
        bas.setOpaque(false);
        JPanel reactions = new JPanel(new GridLayout(1, 4, 6, 0));
        reactions.setOpaque(false);
        for (String r : new String[]{"Bravo !", "Wow !", "Haha", "GG"}) {
            Bouton b = new Bouton(r, Theme.SURFACE_2);
            b.setFont(Theme.police(12, true));
            b.setBorder(Theme.marge(6, 4, 6, 4));
            b.addActionListener(e -> envoyerReaction.accept(r));
            reactions.add(b);
        }
        JPanel saisie = new JPanel(new BorderLayout(6, 0));
        saisie.setOpaque(false);
        JTextField champ = Theme.champ("");
        champ.setFont(Theme.police(13, false));
        Bouton envoyer = new Bouton("Envoyer", Theme.ACCENT);
        envoyer.setFont(Theme.police(13, true));
        Runnable action = () -> {
            envoyerMessage.accept(champ.getText());
            champ.setText("");
        };
        champ.addActionListener(e -> action.run());
        envoyer.addActionListener(e -> action.run());
        saisie.add(champ, BorderLayout.CENTER);
        saisie.add(envoyer, BorderLayout.EAST);
        bas.add(reactions, BorderLayout.NORTH);
        bas.add(saisie, BorderLayout.SOUTH);
        p.add(bas, BorderLayout.SOUTH);
        return p;
    }

    // =====================================================================
    //  Barre d'état des technologies
    // =====================================================================

    public static class BarreEtat extends Bandeau {
        private final List<Voyant> voyants = new ArrayList<>();
        private final JLabel info = Theme.label("", 12, false, Theme.TEXTE_DOUX);

        public BarreEtat(String... technos) {
            super(new BorderLayout(), true);
            setBorder(Theme.marge(7, 14, 7, 14));
            JPanel gauche = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 0));
            gauche.setOpaque(false);
            for (String t : technos) {
                Voyant v = new Voyant(t);
                voyants.add(v);
                gauche.add(v);
            }
            add(gauche, BorderLayout.WEST);
            add(info, BorderLayout.EAST);
        }

        public void etat(String techno, boolean ok, String detail) {
            for (Voyant v : voyants) {
                if (v.nom.equals(techno)) {
                    v.ok = ok;
                    v.detail = detail;
                    v.repaint();
                }
            }
        }

        public void info(String texte) {
            info.setText(texte);
        }

        private static final class Voyant extends JComponent {
            final String nom;
            boolean ok;
            String detail = "";

            Voyant(String nom) {
                this.nom = nom;
                setPreferredSize(new Dimension(230, 20));
            }

            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                lisser(g);
                g.setColor(ok ? Theme.SUCCES : Theme.ERREUR);
                g.fillOval(0, 6, 9, 9);
                g.setFont(Theme.police(12, true));
                g.setColor(Theme.TEXTE);
                g.drawString(nom, 15, 15);
                g.setFont(Theme.police(12, false));
                g.setColor(Theme.TEXTE_DOUX);
                g.drawString(detail, 15 + g.getFontMetrics(Theme.police(12, true)).stringWidth(nom) + 6, 15);
                g.dispose();
            }
        }
    }

    /** Marges internes utilitaires. */
    static Insets insets(int v, int h) {
        return new Insets(v, h, v, h);
    }
}
