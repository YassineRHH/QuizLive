package quizlive.client.ui;

import quizlive.client.QuestionInfo;
import quizlive.client.QuizClient;
import quizlive.client.QuizListener;
import quizlive.common.Question;
import quizlive.common.QuizException;
import quizlive.common.ScoreEntry;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * Interface de l'animateur (à projeter en classe).
 *
 *  - RMI : vérification du code, thèmes, ajout de questions, lancement / arrêt de la partie ;
 *  - JMS : suivi en direct (questions, réponses reçues, révélation, classement, chat).
 *
 * Le journal réseau, à droite, affiche chaque échange avec sa technologie :
 * il montre concrètement le rôle de RMI et de JMS pendant la démonstration.
 */
public class HostFrame extends JFrame implements QuizListener {

    private QuizClient client;
    private String code;

    private final Widgets.BarreEtat barreEtat = new Widgets.BarreEtat("RMI", "JMS");
    private final Widgets.Classement classement = new Widgets.Classement(null);
    private final Widgets.Journal journal = new Widgets.Journal();
    private final JLabel lblEtat = Theme.label("", 14, true, Theme.TEXTE_DOUX);
    private final JLabel lblJoueurs = Theme.label("0 joueur connecté", 14, true, Theme.C_TCP);

    // configuration
    private final JComboBox<String> comboThemes = new JComboBox<>();
    private final JSpinner spinNb = new JSpinner(new SpinnerNumberModel(5, 1, 50, 1));
    private final Widgets.Bouton btnLancer = new Widgets.Bouton("▶  Lancer la partie", Theme.ACCENT);
    private final Widgets.Bouton btnArreter = new Widgets.Bouton("■  Arrêter", Theme.ERREUR);
    private final Widgets.Bouton btnReinit = new Widgets.Bouton("↺  Remettre les scores à zéro", Theme.SURFACE_2);

    // écran de projection
    private final CardLayout cartesProjection = new CardLayout();
    private final JPanel projection = new JPanel(cartesProjection);
    private final JLabel lblNumero = Theme.label("", 15, true, Theme.TEXTE_DOUX);
    private final Widgets.BarreTemps chronoCercle = new Widgets.BarreTemps();
    private final JLabel lblEnonce = Theme.label("", 26, true, Theme.TEXTE);
    private final Widgets.Bouton[] tuiles = new Widgets.Bouton[4];
    private final JProgressBar barreReponses = new JProgressBar();
    private final Widgets.Repartition repartition = new Widgets.Repartition();
    private final JLabel lblRevelation = Theme.label(" ", 18, true, Theme.OR);
    private final JLabel lblAccueil = Theme.label("Prêt à lancer une partie", 30, true, Theme.TEXTE);
    private final JLabel lblAccueilInfo = Theme.label("", 16, false, Theme.TEXTE_DOUX);
    private Timer chrono;
    private QuestionInfo questionCourante;

    public HostFrame() {
        super("QuizLive - Animateur");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1280, 760));
        setContentPane(ecranConnexion());
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                if (chrono != null) {
                    chrono.stop();
                }
                if (client != null) {
                    client.deconnecter();
                }
            }
        });
    }

    // =====================================================================
    //  Connexion
    // =====================================================================

    private JPanel ecranConnexion() {
        JPanel fond = new Widgets.Fond(new GridBagLayout());
        Widgets.Carte carte = new Widgets.Carte(new GridBagLayout(), Theme.SURFACE);
        carte.setBorder(Theme.marge(34, 40, 34, 40));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(4, 0, 4, 0);

        Widgets.Logo logo = new Widgets.Logo(46);
        JLabel sous = Theme.label("Espace animateur", 16, true, Theme.ACCENT);
        sous.setHorizontalAlignment(SwingConstants.CENTER);
        JTextField champHote = Theme.champ(System.getProperty("quizlive.host", "localhost"));
        JPasswordField champCode = new JPasswordField();
        Theme.styliserChamp(champCode);
        champCode.setPreferredSize(new Dimension(340, 42));
        JLabel erreur = Theme.label(" ", 13, false, Theme.ERREUR);
        Widgets.Bouton entrer = new Widgets.Bouton("Se connecter", Theme.ACCENT);
        entrer.setFont(Theme.police(17, true));

        carte.add(logo, c);
        c.insets = new Insets(0, 0, 24, 0);
        carte.add(sous, c);
        c.insets = new Insets(4, 0, 4, 0);
        carte.add(Theme.label("Adresse du serveur", 13, true, Theme.TEXTE_DOUX), c);
        carte.add(champHote, c);
        c.insets = new Insets(12, 0, 4, 0);
        carte.add(Theme.label("Code animateur", 13, true, Theme.TEXTE_DOUX), c);
        c.insets = new Insets(4, 0, 4, 0);
        carte.add(champCode, c);
        carte.add(erreur, c);
        c.insets = new Insets(10, 0, 0, 0);
        c.ipady = 10;
        carte.add(entrer, c);

        Runnable action = () -> {
            entrer.setEnabled(false);
            entrer.setText("Connexion...");
            String h = champHote.getText().trim();
            String cd = new String(champCode.getPassword());
            new SwingWorker<Void, Void>() {
                QuizClient c;

                @Override
                protected Void doInBackground() throws Exception {
                    c = new QuizClient(h);
                    c.ajouterEcouteur(HostFrame.this);
                    c.connecterAnimateur(cd);
                    return null;
                }

                @Override
                protected void done() {
                    try {
                        get();
                        client = c;
                        code = cd;
                        afficherEcranPrincipal();
                    } catch (Exception ex) {
                        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                        erreur.setText(cause instanceof QuizException ? cause.getMessage()
                                : "Serveur injoignable sur " + h);
                        entrer.setEnabled(true);
                        entrer.setText("Se connecter");
                        if (c != null) {
                            c.deconnecter();
                        }
                    }
                }
            }.execute();
        };
        entrer.addActionListener(e -> action.run());
        champCode.addActionListener(e -> action.run());
        fond.add(carte);
        return fond;
    }

    // =====================================================================
    //  Écran principal
    // =====================================================================

    private void afficherEcranPrincipal() {
        JPanel racine = new Widgets.Fond(new BorderLayout());

        JPanel entete = new Widgets.Bandeau(new BorderLayout(), false);
        entete.setBorder(Theme.marge(12, 22, 12, 22));
        JPanel titre = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        titre.setOpaque(false);
        titre.add(new Widgets.Logo(26));
        titre.add(Theme.label("Animateur", 15, true, Theme.ACCENT));
        entete.add(titre, BorderLayout.WEST);
        JPanel etat = new JPanel(new FlowLayout(FlowLayout.RIGHT, 18, 0));
        etat.setOpaque(false);
        etat.add(lblJoueurs);
        etat.add(lblEtat);
        entete.add(etat, BorderLayout.EAST);
        racine.add(entete, BorderLayout.NORTH);

        JPanel corps = new JPanel(new BorderLayout(14, 0));
        corps.setOpaque(false);
        corps.setBorder(Theme.marge(16, 16, 16, 16));
        corps.add(colonneGauche(), BorderLayout.WEST);
        corps.add(ecranProjection(), BorderLayout.CENTER);
        corps.add(colonneDroite(), BorderLayout.EAST);
        racine.add(corps, BorderLayout.CENTER);

        barreEtat.etat("RMI", true, "service QuizService (JNDI)");
        barreEtat.etat("JMS", true, "abonné aux topics quiz.*");
        barreEtat.info("Serveur : " + client.getHost());
        racine.add(barreEtat, BorderLayout.SOUTH);

        setContentPane(racine);
        revalidate();
        repaint();

        journal.ajouter("RMI", Theme.C_RMI, "lookup(\"QuizService\") via JNDI : connecté");
        rafraichirThemes();
        rafraichirEtat();
        rmi("getClassement()", () -> client.service().getClassement(), this::majClassement);
    }

    private JComponent colonneGauche() {
        JPanel col = new JPanel(new BorderLayout(0, 14));
        col.setOpaque(false);
        col.setPreferredSize(new Dimension(300, 100));

        Widgets.Carte partie = new Widgets.Carte(new GridBagLayout(), Theme.SURFACE);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        c.insets = new Insets(3, 0, 3, 0);
        partie.add(Widgets.titreSection("Nouvelle partie"), c);
        partie.add(Theme.label("Thème", 13, true, Theme.TEXTE_DOUX), c);
        Theme.styliserCombo(comboThemes);
        partie.add(comboThemes, c);
        c.insets = new Insets(10, 0, 3, 0);
        partie.add(Theme.label("Nombre de questions", 13, true, Theme.TEXTE_DOUX), c);
        c.insets = new Insets(3, 0, 3, 0);
        Theme.styliserSpinner(spinNb);
        partie.add(spinNb, c);
        c.insets = new Insets(14, 0, 4, 0);
        c.ipady = 8;
        btnLancer.addActionListener(e -> lancer());
        partie.add(btnLancer, c);
        c.insets = new Insets(4, 0, 4, 0);
        btnArreter.addActionListener(e -> rmiAction("arreterPartie()", () -> {
            client.service().arreterPartie(code);
            return null;
        }));
        partie.add(btnArreter, c);
        btnReinit.addActionListener(e -> rmiAction("reinitialiserScores()", () -> {
            client.service().reinitialiserScores(code);
            return null;
        }));
        partie.add(btnReinit, c);

        Widgets.Carte banque = new Widgets.Carte(new GridBagLayout(), Theme.SURFACE);
        GridBagConstraints b = new GridBagConstraints();
        b.gridx = 0;
        b.fill = GridBagConstraints.HORIZONTAL;
        b.weightx = 1;
        b.insets = new Insets(4, 0, 4, 0);
        banque.add(Widgets.titreSection("Banque de questions (RMI)"), b);
        Widgets.Bouton btnAjouter = new Widgets.Bouton("+  Ajouter une question", Theme.ACCENT);
        btnAjouter.addActionListener(e -> new DialogueQuestion().setVisible(true));
        Widgets.Bouton btnVoir = new Widgets.Bouton("Voir les questions", Theme.SURFACE_2);
        btnVoir.addActionListener(e -> voirQuestions());
        b.ipady = 6;
        banque.add(btnAjouter, b);
        banque.add(btnVoir, b);

        col.add(partie, BorderLayout.NORTH);
        col.add(banque, BorderLayout.SOUTH);
        return col;
    }

    private JComponent ecranProjection() {
        projection.setOpaque(false);

        // --- accueil ---
        Widgets.Carte accueil = new Widgets.Carte(new GridBagLayout(), Theme.SURFACE);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.insets = new Insets(6, 0, 6, 0);
        accueil.add(lblAccueil, c);
        accueil.add(lblAccueilInfo, c);
        JLabel aide = Theme.label("<html><div style='text-align:center;width:420px'>Les joueurs rejoignent avec "
                + "<b>l'adresse de ce serveur</b> et un pseudo. Choisissez un thème, puis lancez la partie.</div></html>",
                14, false, Theme.TEXTE_DOUX);
        c.insets = new Insets(20, 0, 0, 0);
        accueil.add(aide, c);

        // --- question en cours ---
        JPanel question = new JPanel(new BorderLayout(0, 14));
        question.setOpaque(false);
        JPanel haut = new JPanel(new BorderLayout(0, 4));
        haut.setOpaque(false);
        lblNumero.setHorizontalAlignment(SwingConstants.CENTER);
        haut.add(lblNumero, BorderLayout.NORTH);
        JPanel cercle = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        cercle.setOpaque(false);
        chronoCercle.setPreferredSize(new Dimension(80, 80));
        cercle.add(chronoCercle);
        haut.add(cercle, BorderLayout.CENTER);
        question.add(haut, BorderLayout.NORTH);

        // Énoncé dans le cadre hexagonal doré, puis progression des réponses en dessous
        JPanel carteEnonce = new JPanel(new BorderLayout(0, 12));
        carteEnonce.setOpaque(false);
        Widgets.CadreHex cadre = new Widgets.CadreHex(new BorderLayout());
        cadre.setBorder(Theme.marge(22, 70, 22, 70));
        lblEnonce.setHorizontalAlignment(SwingConstants.CENTER);
        cadre.add(lblEnonce, BorderLayout.CENTER);
        carteEnonce.add(cadre, BorderLayout.NORTH);
        JPanel progression = new JPanel(new BorderLayout(0, 6));
        progression.setOpaque(false);
        barreReponses.setStringPainted(true);
        barreReponses.setFont(Theme.police(13, true));
        barreReponses.setForeground(Theme.ACCENT);
        barreReponses.setBackground(Theme.CHAMP);
        barreReponses.setBorderPainted(false);
        barreReponses.setPreferredSize(new Dimension(100, 22));
        progression.add(barreReponses, BorderLayout.NORTH);
        lblRevelation.setHorizontalAlignment(SwingConstants.CENTER);
        progression.add(lblRevelation, BorderLayout.CENTER);
        repartition.setPreferredSize(new Dimension(360, 130));
        progression.add(repartition, BorderLayout.SOUTH);
        carteEnonce.add(progression, BorderLayout.CENTER);
        question.add(carteEnonce, BorderLayout.CENTER);

        JPanel grille = new JPanel(new GridLayout(2, 2, 20, 12));
        grille.setOpaque(false);
        for (int i = 0; i < 4; i++) {
            tuiles[i] = new Widgets.Bouton("", Theme.COULEURS_REPONSES[i]).reponse(Theme.SYMBOLES[i]);
            tuiles[i].setPreferredSize(new Dimension(200, 64));
            tuiles[i].setFont(Theme.police(17, true));
            grille.add(tuiles[i]);
        }
        question.add(grille, BorderLayout.SOUTH);

        projection.add(accueil, "accueil");
        projection.add(question, "question");
        return projection;
    }

    private JComponent colonneDroite() {
        JPanel col = new JPanel(new GridLayout(2, 1, 0, 14));
        col.setOpaque(false);
        col.setPreferredSize(new Dimension(360, 100));
        Widgets.Carte cClass = new Widgets.Carte(new BorderLayout(), Theme.SURFACE);
        cClass.add(Widgets.titreSection("Joueurs et classement"), BorderLayout.NORTH);
        cClass.add(classement, BorderLayout.CENTER);
        Widgets.Carte cJournal = new Widgets.Carte(new BorderLayout(), Theme.SURFACE);
        cJournal.add(Widgets.titreSection("Journal réseau (RMI / JMS)"), BorderLayout.NORTH);
        cJournal.add(journal, BorderLayout.CENTER);
        col.add(cClass);
        col.add(cJournal);
        return col;
    }

    // =====================================================================
    //  Appels RMI (toujours hors de l'EDT)
    // =====================================================================

    private <T> void rmi(String description, Callable<T> appel, Consumer<T> succes) {
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return appel.call();
            }

            @Override
            protected void done() {
                try {
                    T r = get();
                    if (succes != null) {
                        succes.accept(r);
                    }
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    journal.ajouter("RMI", Theme.ERREUR, description + " : " + cause.getMessage());
                    if (cause instanceof QuizException) {
                        JOptionPane.showMessageDialog(HostFrame.this, cause.getMessage(), "QuizLive",
                                JOptionPane.WARNING_MESSAGE);
                    } else {
                        barreEtat.etat("RMI", false, "erreur");
                    }
                }
            }
        }.execute();
    }

    private void rmiAction(String description, Callable<Void> appel) {
        rmi(description, appel, r -> {
            journal.ajouter("RMI", Theme.C_RMI, description + " -> OK");
            rafraichirEtat();
        });
    }

    private void lancer() {
        String theme = (String) comboThemes.getSelectedItem();
        int nb = (Integer) spinNb.getValue();
        rmiAction("lancerPartie(\"" + theme + "\", " + nb + ")", () -> {
            client.service().lancerPartie(theme, nb, code);
            return null;
        });
    }

    private void rafraichirThemes() {
        rmi("getThemes()", () -> client.service().getThemes(), themes -> {
            Object choix = comboThemes.getSelectedItem();
            comboThemes.setModel(new DefaultComboBoxModel<>(themes.toArray(new String[0])));
            if (choix != null) {
                for (String t : themes) {
                    if (t.startsWith(choix.toString().replaceAll(" \\(\\d+\\)$", "") + " (")) {
                        comboThemes.setSelectedItem(t);
                    }
                }
            }
        });
    }

    private void rafraichirEtat() {
        if (client == null) {
            return; // événement reçu pendant la connexion : l'écran principal n'existe pas encore
        }
        rmi("getEtatPartie()", () -> client.service().getEtatPartie(), e -> {
            lblEtat.setText(e.replace("_", " "));
            boolean enCours = e.startsWith("EN_COURS");
            btnLancer.setEnabled(!enCours);
            btnArreter.setEnabled(enCours);
            btnReinit.setEnabled(!enCours);
        });
    }

    private void voirQuestions() {
        String theme = (String) comboThemes.getSelectedItem();
        rmi("getQuestions()", () -> client.service().getQuestions(theme), liste -> {
            DefaultTableModel modele = new DefaultTableModel(
                    new String[]{"#", "Thème", "Question", "Bonne réponse", "Durée"}, 0) {
                @Override
                public boolean isCellEditable(int r, int c) {
                    return false;
                }
            };
            for (Question q : liste) {
                modele.addRow(new Object[]{q.getId(), q.getTheme(), q.getEnonce(),
                        q.getChoix()[q.getBonneReponse()], q.getDureeSecondes() + " s"});
            }
            JTable table = new JTable(modele);
            table.setRowHeight(26);
            table.getColumnModel().getColumn(0).setMaxWidth(40);
            table.getColumnModel().getColumn(2).setPreferredWidth(420);
            JScrollPane sp = new JScrollPane(table);
            sp.setPreferredSize(new Dimension(820, 420));
            JOptionPane.showMessageDialog(this, sp, liste.size() + " question(s) - " + theme,
                    JOptionPane.PLAIN_MESSAGE);
        });
    }

    // =====================================================================
    //  Notifications JMS
    // =====================================================================

    @Override
    public void question(QuestionInfo q) {
        SwingUtilities.invokeLater(() -> {
            if (q.finAt < System.currentTimeMillis()) {
                return; // dernière question retenue par le broker, déjà terminée
            }
            questionCourante = q;
            journal.ajouter("JMS", Theme.C_JMS, "quiz.questions : question " + q.index + "/" + q.total);
            lblEtat.setText("EN COURS : " + q.theme + " - question " + q.index + "/" + q.total);
            lblNumero.setText(("Question " + q.index + " / " + q.total + "  ·  " + q.theme).toUpperCase());
            lblEnonce.setText(Theme.html(q.enonce, 400, "center"));
            for (int i = 0; i < 4; i++) {
                tuiles[i].setText(Theme.html(q.choix[i], 170, "left"));
                tuiles[i].setCouleur(null);
                tuiles[i].setAttenue(false);
                tuiles[i].setSelectionne(false);
            }
            barreReponses.setValue(0);
            barreReponses.setMaximum(1);
            barreReponses.setString("En attente des réponses...");
            lblRevelation.setText(" ");
            repartition.setVisible(false);
            cartesProjection.show(projection, "question");
            demarrerChrono(q);
        });
    }

    private void demarrerChrono(QuestionInfo q) {
        if (chrono != null) {
            chrono.stop();
        }
        chrono = new Timer(200, e -> {
            long reste = Math.max(0, q.finAt - System.currentTimeMillis());
            chronoCercle.maj((int) Math.ceil(reste / 1000.0), q.duree);
            if (reste == 0) {
                ((Timer) e.getSource()).stop();
            }
        });
        chrono.start();
    }

    @Override
    public void revelation(int questionId, int bonne, String texteBonne, int[] distribution, int recues) {
        SwingUtilities.invokeLater(() -> {
            if (chrono != null) {
                chrono.stop();
            }
            chronoCercle.maj(0, 1);
            for (int i = 0; i < 4; i++) {
                // Comme à la télé : la bonne réponse s'allume en vert, les autres s'éteignent
                tuiles[i].setCouleur(i == bonne ? new Color(0x1E9E55) : null);
                tuiles[i].setAttenue(i != bonne);
                tuiles[i].setSelectionne(i == bonne);
            }
            lblRevelation.setText("Bonne réponse : " + texteBonne + "   (" + distribution[bonne] + " / " + recues + ")");
            repartition.maj(distribution, bonne);
            repartition.setVisible(true);
            journal.ajouter("JMS", Theme.C_JMS, "quiz.evenements : REVELATION (" + recues + " réponses)");
        });
    }

    @Override
    public void classement(List<ScoreEntry> liste) {
        SwingUtilities.invokeLater(() -> majClassement(liste));
    }

    private void majClassement(List<ScoreEntry> liste) {
        classement.maj(liste);
        long connectes = liste.stream().filter(ScoreEntry::isConnecte).count();
        lblJoueurs.setText(connectes + " joueur" + (connectes > 1 ? "s" : "") + " connecté" + (connectes > 1 ? "s" : ""));
    }

    @Override
    public void chat(String auteur, String texte, boolean reaction) {
        SwingUtilities.invokeLater(() -> journal.ajouter("JMS", Theme.C_JMS,
                "quiz.chat : " + auteur + (reaction ? " réagit " : " : ") + texte));
    }

    @Override
    public void evenement(String type, Map<String, Object> d) {
        SwingUtilities.invokeLater(() -> {
            switch (type) {
                case "REPONSES":
                    int recues = ((Number) d.get("recues")).intValue();
                    int attendues = Math.max(recues, ((Number) d.get("attendues")).intValue());
                    barreReponses.setMaximum(Math.max(1, attendues));
                    barreReponses.setValue(recues);
                    barreReponses.setString(recues + " / " + attendues + " réponse(s) reçue(s)");
                    journal.ajouter("JMS", Theme.C_JMS, "quiz.reponses : " + recues + "/" + attendues);
                    break;
                case "PARTIE_LANCEE":
                    journal.ajouter("JMS", Theme.C_JMS, "PARTIE_LANCEE : " + d.get("theme") + ", " + d.get("total") + " question(s)");
                    lblAccueil.setText("3... 2... 1...");
                    lblAccueilInfo.setText("Thème " + d.get("theme") + " - " + d.get("total") + " question(s)");
                    cartesProjection.show(projection, "accueil");
                    rafraichirEtat();
                    break;
                case "FIN":
                    journal.ajouter("JMS", Theme.C_JMS, "FIN de la partie");
                    Object p0 = d.get("podium0");
                    lblAccueil.setText(p0 == null ? "Partie terminée" : "Vainqueur : " + p0.toString().split(":")[0] + " !");
                    lblAccueilInfo.setText(p0 == null ? "" : p0.toString().split(":")[1] + " points");
                    cartesProjection.show(projection, "accueil");
                    rafraichirEtat();
                    break;
                case "PARTIE_ARRETEE":
                    journal.ajouter("JMS", Theme.C_JMS, "PARTIE_ARRETEE");
                    lblAccueil.setText("Partie arrêtée");
                    lblAccueilInfo.setText("");
                    cartesProjection.show(projection, "accueil");
                    rafraichirEtat();
                    break;
                case "REINITIALISATION":
                    lblAccueil.setText("Prêt à lancer une partie");
                    lblAccueilInfo.setText("Scores remis à zéro");
                    cartesProjection.show(projection, "accueil");
                    rafraichirEtat();
                    break;
                case "JOUEUR_REJOINT":
                    journal.ajouter("TCP", Theme.C_TCP, d.get("pseudo") + " a rejoint (" + d.get("connectes") + " en ligne)");
                    rafraichirEtat();
                    break;
                case "JOUEUR_PARTI":
                    journal.ajouter("TCP", Theme.ERREUR, d.get("pseudo") + " est parti (" + d.get("connectes") + " en ligne)");
                    rafraichirEtat();
                    break;
                case "JOUEUR_PRET":
                    journal.ajouter("TCP", Theme.C_TCP, d.get("pseudo") + " est prêt (" + d.get("prets") + "/" + d.get("connectes") + ")");
                    rafraichirEtat();
                    break;
                default:
                    break;
            }
        });
    }

    @Override
    public void connexionPerdue(String techno, String message) {
        SwingUtilities.invokeLater(() -> {
            barreEtat.etat(techno, false, "déconnecté");
            journal.ajouter(techno, Theme.ERREUR, message);
        });
    }

    // =====================================================================
    //  Dialogue d'ajout de question (RMI)
    // =====================================================================

    private final class DialogueQuestion extends JDialog {

        DialogueQuestion() {
            super(HostFrame.this, "Ajouter une question", true);
            JPanel p = new JPanel(new GridBagLayout());
            p.setBackground(Theme.SURFACE);
            p.setBorder(Theme.marge(18, 20, 18, 20));
            GridBagConstraints c = new GridBagConstraints();
            c.gridx = 0;
            c.fill = GridBagConstraints.HORIZONTAL;
            c.weightx = 1;
            c.insets = new Insets(3, 0, 3, 0);

            JTextField theme = Theme.champ("DAR");
            JTextField enonce = Theme.champ("");
            JTextField[] choix = new JTextField[4];
            JComboBox<String> bonne = new JComboBox<>(new String[]{"1 ▲", "2 ◆", "3 ●", "4 ■"});
            Theme.styliserCombo(bonne);
            bonne.setFont(Theme.symboles(14));
            JSpinner duree = new JSpinner(new SpinnerNumberModel(20, 5, 120, 5));
            Theme.styliserSpinner(duree);
            JLabel erreur = Theme.label(" ", 13, false, Theme.ERREUR);

            p.add(Theme.label("Thème", 13, true, Theme.TEXTE_DOUX), c);
            p.add(theme, c);
            p.add(Theme.label("Question", 13, true, Theme.TEXTE_DOUX), c);
            p.add(enonce, c);
            for (int i = 0; i < 4; i++) {
                JLabel l = Theme.label(Theme.SYMBOLES[i] + "  Proposition " + (i + 1), 13, true, Theme.COULEURS_REPONSES[i]);
                l.setFont(Theme.symboles(13));
                p.add(l, c);
                choix[i] = Theme.champ("");
                p.add(choix[i], c);
            }
            JPanel ligne = new JPanel(new GridLayout(2, 2, 10, 2));
            ligne.setOpaque(false);
            ligne.add(Theme.label("Bonne réponse", 13, true, Theme.TEXTE_DOUX));
            ligne.add(Theme.label("Durée (secondes)", 13, true, Theme.TEXTE_DOUX));
            ligne.add(bonne);
            ligne.add(duree);
            c.insets = new Insets(8, 0, 3, 0);
            p.add(ligne, c);
            p.add(erreur, c);

            Widgets.Bouton valider = new Widgets.Bouton("Ajouter (RMI)", Theme.SUCCES);
            valider.addActionListener(e -> {
                Question q;
                try {
                    String[] t = new String[4];
                    for (int i = 0; i < 4; i++) {
                        t[i] = choix[i].getText().trim();
                    }
                    q = new Question(theme.getText(), enonce.getText(), t, bonne.getSelectedIndex(),
                            (Integer) duree.getValue());
                } catch (IllegalArgumentException ex) {
                    erreur.setText(ex.getMessage()); // validation locale avant l'appel distant
                    return;
                }
                valider.setEnabled(false);
                rmi("ajouterQuestion()", () -> client.service().ajouterQuestion(q, code), id -> {
                    journal.ajouter("RMI", Theme.C_RMI, "ajouterQuestion() -> question #" + id + " (" + q.getTheme() + ")");
                    rafraichirThemes();
                    dispose();
                });
            });
            c.insets = new Insets(10, 0, 0, 0);
            c.ipady = 6;
            p.add(valider, c);

            setContentPane(p);
            setSize(520, 640);
            setLocationRelativeTo(HostFrame.this);
        }
    }

    public static void main(String[] args) {
        Theme.installer();
        SwingUtilities.invokeLater(() -> new HostFrame().setVisible(true));
    }
}
