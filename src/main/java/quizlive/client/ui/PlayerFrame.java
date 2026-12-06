package quizlive.client.ui;

import quizlive.client.QuestionInfo;
import quizlive.client.QuizClient;
import quizlive.client.QuizListener;
import quizlive.common.QuizException;
import quizlive.common.ScoreEntry;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Interface graphique d'un joueur.
 *
 * Écrans : connexion -> salle d'attente -> question -> révélation -> ... -> fin.
 * Toutes les notifications réseau arrivent sur des threads JMS / TCP et sont
 * renvoyées sur le thread Swing (EDT) avec SwingUtilities.invokeLater.
 */
public class PlayerFrame extends JFrame implements QuizListener {

    private static final String ATTENTE = "attente";
    private static final String QUESTION = "question";
    private static final String REVELATION = "revelation";
    private static final String FIN = "fin";

    private QuizClient client;
    private String pseudo;

    // --- état de la partie (manipulé uniquement sur l'EDT) ---
    private QuestionInfo questionCourante;
    private int choixFait = -1;
    private boolean dernierCorrect;
    private int derniersPoints;
    private int dernierBonus;
    private int resultatQuestionId = -1;
    private List<ScoreEntry> dernierClassement = new ArrayList<>();
    private int monScore;
    private int monRang;

    // --- composants ---
    private final CardLayout cartes = new CardLayout();
    private final JPanel centre = new JPanel(cartes);
    private final JLabel lblScore = new Widgets.Pastille("0 pts");
    private final JLabel lblRang = new Widgets.Pastille("");
    private final JLabel lblPseudo = new Widgets.Pastille("");
    private final Widgets.BarreEtat barreEtat = new Widgets.BarreEtat("RMI", "JMS", "TCP");
    private final Widgets.Classement classement = new Widgets.Classement(null);
    private final Widgets.Journal journalChat = new Widgets.Journal();

    // salle d'attente
    private final JLabel lblAttenteTitre = Theme.label("Salle d'attente", 30, true, Theme.TEXTE);
    private final JLabel lblAttenteInfo = Theme.label("", 16, false, Theme.TEXTE_DOUX);
    private final JLabel lblPrets = Theme.label("", 15, true, Theme.C_TCP);
    private final JLabel lblCompte = Theme.label(" ", 110, true, Theme.ACCENT);
    private final Widgets.Bouton btnPret = new Widgets.Bouton("Je suis prêt !", Theme.ACCENT);

    // question
    private final JLabel lblNumero = Theme.label("", 15, true, Theme.TEXTE_DOUX);
    private final Widgets.BarreTemps barreTemps = new Widgets.BarreTemps();
    private final JLabel lblEnonce = Theme.label("", 26, true, Theme.TEXTE);
    private final Widgets.Bouton[] boutons = new Widgets.Bouton[4];
    private final JLabel lblEtatQuestion = Theme.label(" ", 15, false, Theme.TEXTE_DOUX);

    // révélation
    private final JLabel lblVerdict = Theme.label("", 34, true, Theme.TEXTE);
    private final JLabel lblPoints = Theme.label("", 18, true, Theme.TEXTE);
    private final JLabel lblBonne = Theme.label("", 17, false, Theme.TEXTE);
    private final Widgets.Repartition repartition = new Widgets.Repartition();
    private final JLabel lblPosition = Theme.label("", 15, false, Theme.TEXTE_DOUX);

    // fin
    private final Podium podium = new Podium();
    private final JLabel lblFin = Theme.label("", 18, true, Theme.TEXTE);

    public PlayerFrame() {
        super("QuizLive - Joueur");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1100, 720));
        getContentPane().setBackground(Theme.FOND);
        setContentPane(ecranConnexion());
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                if (client != null) {
                    client.deconnecter();
                }
            }
        });
    }

    // =====================================================================
    //  Écran de connexion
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
        JLabel slogan = Theme.label("Le quiz multijoueur en temps réel", 15, false, Theme.TEXTE_DOUX);
        slogan.setHorizontalAlignment(SwingConstants.CENTER);
        JLabel technos = Theme.label("JMS  ·  RMI / JNDI  ·  Sockets TCP", 13, true, Theme.OR);
        technos.setHorizontalAlignment(SwingConstants.CENTER);

        JTextField champHote = Theme.champ(System.getProperty("quizlive.host", "localhost"));
        JTextField champPseudo = Theme.champ("");
        JLabel erreur = Theme.label(" ", 13, false, Theme.ERREUR);
        Widgets.Bouton rejoindre = new Widgets.Bouton("Rejoindre la partie", Theme.ACCENT);
        rejoindre.setFont(Theme.police(17, true));

        carte.add(logo, c);
        carte.add(slogan, c);
        c.insets = new Insets(2, 0, 26, 0);
        carte.add(technos, c);
        c.insets = new Insets(4, 0, 4, 0);
        carte.add(Theme.label("Adresse du serveur", 13, true, Theme.TEXTE_DOUX), c);
        carte.add(champHote, c);
        c.insets = new Insets(12, 0, 4, 0);
        carte.add(Theme.label("Votre pseudo", 13, true, Theme.TEXTE_DOUX), c);
        c.insets = new Insets(4, 0, 4, 0);
        carte.add(champPseudo, c);
        carte.add(erreur, c);
        c.insets = new Insets(10, 0, 0, 0);
        c.ipady = 10;
        carte.add(rejoindre, c);
        champPseudo.setPreferredSize(new Dimension(340, 42));

        Runnable action = () -> {
            String p = champPseudo.getText().trim();
            if (p.isEmpty()) {
                erreur.setText("Choisissez un pseudo.");
                return;
            }
            rejoindre.setEnabled(false);
            rejoindre.setText("Connexion...");
            erreur.setText(" ");
            connecter(champHote.getText().trim(), p, erreur, rejoindre);
        };
        rejoindre.addActionListener(e -> action.run());
        champPseudo.addActionListener(e -> action.run());

        fond.add(carte);
        SwingUtilities.invokeLater(champPseudo::requestFocusInWindow);
        return fond;
    }

    /** Connexion en arrière-plan (RMI -> JMS -> TCP) pour ne pas bloquer l'interface. */
    private void connecter(String hote, String p, JLabel erreur, Widgets.Bouton bouton) {
        new SwingWorker<String, Void>() {
            QuizClient c;

            @Override
            protected String doInBackground() throws Exception {
                c = new QuizClient(hote);
                c.ajouterEcouteur(PlayerFrame.this);
                return c.connecterJoueur(p);
            }

            @Override
            protected void done() {
                try {
                    get();
                    client = c;
                    pseudo = c.getPseudo();
                    afficherEcranPrincipal();
                    try {
                        majClassement(client.service().getClassement()); // RMI : état initial
                    } catch (Exception ignored) {
                        // le classement arrivera par JMS
                    }
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    String msg = cause instanceof QuizException ? cause.getMessage()
                            : "Serveur injoignable sur " + hote + " (" + cause.getClass().getSimpleName() + ")";
                    erreur.setText(Theme.html(msg, 320, "left"));
                    bouton.setEnabled(true);
                    bouton.setText("Rejoindre la partie");
                    if (c != null) {
                        c.deconnecter();
                    }
                }
            }
        }.execute();
    }

    // =====================================================================
    //  Écran principal
    // =====================================================================

    private void afficherEcranPrincipal() {
        JPanel racine = new Widgets.Fond(new BorderLayout());
        racine.add(entete(), BorderLayout.NORTH);

        centre.setOpaque(false);
        centre.setBorder(Theme.marge(18, 22, 18, 12));
        centre.add(ecranAttente(), ATTENTE);
        centre.add(ecranQuestion(), QUESTION);
        centre.add(ecranRevelation(), REVELATION);
        centre.add(ecranFin(), FIN);
        racine.add(centre, BorderLayout.CENTER);
        racine.add(barreLaterale(), BorderLayout.EAST);

        barreEtat.etat("RMI", true, "inscrit");
        barreEtat.etat("JMS", true, "5 topics + 1 queue");
        barreEtat.etat("TCP", true, "connecté");
        barreEtat.info("Serveur : " + client.getHost());
        racine.add(barreEtat, BorderLayout.SOUTH);

        lblPseudo.setText(pseudo);
        classement.setMoi(pseudo);
        setContentPane(racine);
        revalidate();
        repaint();
        cartes.show(centre, ATTENTE);
        journalChat.ajouter("QuizLive", Theme.ACCENT, "Bienvenue " + pseudo + " !");
        ecranPret = true;
        enAttente.forEach(Runnable::run);
        enAttente.clear();
    }

    private JComponent entete() {
        JPanel h = new Widgets.Bandeau(new BorderLayout(), false);
        h.setBorder(Theme.marge(12, 22, 12, 22));
        h.add(new Widgets.Logo(28), BorderLayout.WEST);
        JPanel droite = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        droite.setOpaque(false);
        droite.add(lblPseudo);
        droite.add(lblRang);
        droite.add(lblScore);
        h.add(droite, BorderLayout.EAST);
        return h;
    }

    private JComponent barreLaterale() {
        JPanel p = new JPanel(new GridLayout(2, 1, 0, 14));
        p.setOpaque(false);
        p.setPreferredSize(new Dimension(340, 100));
        p.setBorder(Theme.marge(18, 0, 18, 18));

        Widgets.Carte cClassement = new Widgets.Carte(new BorderLayout(), Theme.SURFACE);
        cClassement.add(Widgets.titreSection("Classement en direct"), BorderLayout.NORTH);
        cClassement.add(classement, BorderLayout.CENTER);

        Widgets.Carte cChat = new Widgets.Carte(new BorderLayout(), Theme.SURFACE);
        cChat.add(Widgets.titreSection("Chat de la partie (JMS)"), BorderLayout.NORTH);
        cChat.add(Widgets.chat(journalChat, t -> envoyerChat(t, false), t -> envoyerChat(t, true)),
                BorderLayout.CENTER);

        p.add(cClassement);
        p.add(cChat);
        return p;
    }

    private JComponent ecranAttente() {
        Widgets.Carte carte = new Widgets.Carte(new GridBagLayout(), Theme.SURFACE);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.insets = new Insets(6, 0, 6, 0);
        lblAttenteInfo.setText("En attente du lancement de la partie par l'animateur...");
        carte.add(lblAttenteTitre, c);
        carte.add(lblAttenteInfo, c);
        carte.add(lblCompte, c);
        carte.add(lblPrets, c);
        c.insets = new Insets(14, 0, 0, 0);
        c.ipadx = 40;
        c.ipady = 12;
        btnPret.setFont(Theme.police(18, true));
        btnPret.addActionListener(e -> {
            client.signalerPret();
            btnPret.setEnabled(false);
            btnPret.setText("Prêt ✓");
        });
        carte.add(btnPret, c);
        return carte;
    }

    private JComponent ecranQuestion() {
        JPanel p = new JPanel(new BorderLayout(0, 16));
        p.setOpaque(false);

        // En haut : numéro de la question + chrono circulaire, centrés
        JPanel haut = new JPanel(new BorderLayout(0, 8));
        haut.setOpaque(false);
        lblNumero.setHorizontalAlignment(SwingConstants.CENTER);
        haut.add(lblNumero, BorderLayout.NORTH);
        JPanel chrono = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        chrono.setOpaque(false);
        chrono.add(barreTemps);
        haut.add(chrono, BorderLayout.CENTER);
        p.add(haut, BorderLayout.NORTH);

        // Au centre : l'énoncé dans un cadre hexagonal doré
        Widgets.CadreHex cadreEnonce = new Widgets.CadreHex(new BorderLayout());
        lblEnonce.setHorizontalAlignment(SwingConstants.CENTER);
        cadreEnonce.add(lblEnonce, BorderLayout.CENTER);
        JPanel centreQuestion = new JPanel(new GridBagLayout());
        centreQuestion.setOpaque(false);
        GridBagConstraints cq = new GridBagConstraints();
        cq.fill = GridBagConstraints.HORIZONTAL;
        cq.weightx = 1;
        centreQuestion.add(cadreEnonce, cq);
        p.add(centreQuestion, BorderLayout.CENTER);

        JPanel bas = new JPanel(new BorderLayout(0, 10));
        bas.setOpaque(false);
        JPanel grille = new JPanel(new GridLayout(2, 2, 22, 14));
        grille.setOpaque(false);
        for (int i = 0; i < 4; i++) {
            final int choix = i;
            boutons[i] = new Widgets.Bouton("", Theme.COULEURS_REPONSES[i]).reponse(Theme.SYMBOLES[i]);
            boutons[i].setPreferredSize(new Dimension(200, 74));
            boutons[i].addActionListener(e -> repondre(choix));
            grille.add(boutons[i]);
        }
        bas.add(grille, BorderLayout.CENTER);
        lblEtatQuestion.setHorizontalAlignment(SwingConstants.CENTER);
        bas.add(lblEtatQuestion, BorderLayout.SOUTH);
        p.add(bas, BorderLayout.SOUTH);
        return p;
    }

    private JComponent ecranRevelation() {
        Widgets.Carte carte = new Widgets.Carte(new GridBagLayout(), Theme.SURFACE);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.insets = new Insets(5, 0, 5, 0);
        carte.add(lblVerdict, c);
        carte.add(lblPoints, c);
        c.insets = new Insets(14, 0, 4, 0);
        carte.add(lblBonne, c);
        c.insets = new Insets(10, 0, 10, 0);
        carte.add(repartition, c);
        carte.add(lblPosition, c);
        return carte;
    }

    private JComponent ecranFin() {
        Widgets.Carte carte = new Widgets.Carte(new BorderLayout(0, 12), Theme.SURFACE);
        JLabel titre = Theme.label("Partie terminée !", 32, true, Theme.TEXTE);
        titre.setHorizontalAlignment(SwingConstants.CENTER);
        carte.add(titre, BorderLayout.NORTH);
        carte.add(podium, BorderLayout.CENTER);
        JPanel bas = new JPanel();
        bas.setOpaque(false);
        bas.setLayout(new BoxLayout(bas, BoxLayout.Y_AXIS));
        lblFin.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel attente = Theme.label("En attente d'une nouvelle partie...", 14, false, Theme.TEXTE_DOUX);
        attente.setAlignmentX(Component.CENTER_ALIGNMENT);
        bas.add(lblFin);
        bas.add(Box.createVerticalStrut(6));
        bas.add(attente);
        carte.add(bas, BorderLayout.SOUTH);
        return carte;
    }

    // =====================================================================
    //  Actions du joueur
    // =====================================================================

    private void repondre(int choix) {
        if (questionCourante == null || choixFait >= 0 || boutons[choix].isAttenue()) {
            return; // déjà répondu, ou temps écoulé
        }
        choixFait = choix;
        for (int i = 0; i < 4; i++) {
            boutons[i].setAttenue(true);
            boutons[i].setSelectionne(i == choix);
        }
        lblEtatQuestion.setText("Réponse " + Theme.SYMBOLES[choix] + " verrouillée  -  en attente des autres joueurs...");
        lblEtatQuestion.setForeground(Theme.OR);
        int qid = questionCourante.id;
        envoyerEnArrierePlan(() -> client.envoyerReponse(qid, choix));   // JMS : Queue quiz.reponses
    }

    private void envoyerChat(String texte, boolean reaction) {
        if (client == null || texte == null || texte.isBlank()) {
            return;
        }
        envoyerEnArrierePlan(() -> client.envoyerChat(texte.trim(), reaction));   // JMS : Topic quiz.chat
    }

    private interface Envoi {
        void executer() throws Exception;
    }

    private void envoyerEnArrierePlan(Envoi envoi) {
        new Thread(() -> {
            try {
                envoi.executer();
            } catch (Exception e) {
                SwingUtilities.invokeLater(() -> barreEtat.etat("JMS", false, "erreur d'envoi"));
            }
        }, "envoi-jms").start();
    }

    // =====================================================================
    //  Notifications réseau (threads JMS / TCP -> EDT)
    // =====================================================================

    /**
     * Les messages JMS peuvent arriver PENDANT la connexion (ex : la question en cours,
     * renvoyée par le broker au consommateur rétroactif), avant que l'écran principal existe.
     * On les met de côté et on les rejoue dès que l'écran est prêt.
     */
    private final List<Runnable> enAttente = new ArrayList<>();
    private boolean ecranPret;

    private void surEdt(Runnable r) {
        SwingUtilities.invokeLater(() -> {
            if (ecranPret) {
                r.run();
            } else {
                enAttente.add(r);
            }
        });
    }

    @Override
    public void question(QuestionInfo q) {
        surEdt(() -> afficherQuestion(q));
    }

    private void afficherQuestion(QuestionInfo q) {
        long restant = q.finAt - System.currentTimeMillis();
        if (restant <= 500 || (questionCourante != null && questionCourante.id == q.id)) {
            return; // question déjà terminée (message retenu par le broker) ou déjà affichée
        }
        questionCourante = q;
        choixFait = -1;
        lblNumero.setText(("Question " + q.index + " / " + q.total + "  ·  " + q.theme).toUpperCase());
        lblEnonce.setText(Theme.html(q.enonce, 500, "center"));
        for (int i = 0; i < 4; i++) {
            boutons[i].setText(Theme.html(q.choix[i], 220, "left"));
            boutons[i].setAttenue(false);
            boutons[i].setSelectionne(false);
        }
        barreTemps.maj((int) Math.ceil(restant / 1000.0), q.duree);
        lblEtatQuestion.setText("Choisissez une réponse : plus vous êtes rapide, plus vous gagnez de points !");
        lblEtatQuestion.setForeground(Theme.TEXTE_DOUX);
        cartes.show(centre, QUESTION);
    }

    @Override
    public void tick(int questionId, int secondes) {
        surEdt(() -> {
            if (questionCourante != null && questionCourante.id == questionId) {
                barreTemps.maj(secondes, questionCourante.duree);
            }
        });
    }

    @Override
    public void tempsEcoule(int questionId) {
        surEdt(() -> {
            if (questionCourante != null && questionCourante.id == questionId) {
                barreTemps.maj(0, questionCourante.duree);
                for (Widgets.Bouton b : boutons) {
                    b.setAttenue(true);
                }
                if (choixFait < 0) {
                    lblEtatQuestion.setText("Temps écoulé !");
                    lblEtatQuestion.setForeground(Theme.ERREUR);
                }
            }
        });
    }

    @Override
    public void resultat(int questionId, boolean correct, int points, int bonusSerie, int score, int serie) {
        surEdt(() -> {
            resultatQuestionId = questionId;
            dernierCorrect = correct;
            derniersPoints = points;
            dernierBonus = bonusSerie;
            monScore = score;
            lblScore.setText(score + " pts");
        });
    }

    @Override
    public void revelation(int questionId, int bonne, String texteBonne, int[] distribution, int recues) {
        surEdt(() -> {
            if (questionCourante == null || questionCourante.id != questionId) {
                return;
            }
            boolean aRepondu = choixFait >= 0;
            boolean correct = aRepondu && choixFait == bonne;
            if (!aRepondu) {
                lblVerdict.setText("Temps écoulé...");
                lblVerdict.setForeground(Theme.TEXTE_DOUX);
                lblPoints.setText("Pas de réponse : 0 point");
            } else if (correct) {
                lblVerdict.setText("Bonne réponse !");
                lblVerdict.setForeground(Theme.SUCCES);
                int pts = resultatQuestionId == questionId ? derniersPoints : 0;
                int bonus = resultatQuestionId == questionId ? dernierBonus : 0;
                lblPoints.setText("+" + pts + " points" + (bonus > 0 ? "   (dont +" + bonus + " bonus de série)" : ""));
            } else {
                lblVerdict.setText("Raté !");
                lblVerdict.setForeground(Theme.ERREUR);
                lblPoints.setText("0 point - la série repart de zéro");
            }
            lblPoints.setForeground(Theme.TEXTE);
            lblBonne.setText("<html>Bonne réponse : <b><font color='#FFD966'>" + Theme.SYMBOLES[bonne] + " : "
                    + texteBonne.replace("<", "&lt;") + "</font></b></html>");
            repartition.maj(distribution, bonne);
            lblPosition.setText(recues + " réponse(s) reçue(s)   ·   question suivante dans quelques secondes...");
            questionCourante = null;
            cartes.show(centre, REVELATION);
        });
    }

    @Override
    public void classement(List<ScoreEntry> liste) {
        surEdt(() -> majClassement(liste));
    }

    private void majClassement(List<ScoreEntry> liste) {
        dernierClassement = liste;
        classement.maj(liste);
        for (ScoreEntry e : liste) {
            if (e.getPseudo().equals(pseudo)) {
                monScore = e.getScore();
                monRang = e.getRang();
                lblScore.setText(monScore + " pts");
                lblRang.setText(monRang + (monRang == 1 ? "er" : "e") + " / " + liste.size());
            }
        }
    }

    @Override
    public void chat(String auteur, String texte, boolean reaction) {
        surEdt(() -> {
            Color c = java.util.Objects.equals(auteur, pseudo) ? Theme.ACCENT : Theme.C_JMS;
            journalChat.ajouter(auteur, c, reaction ? "réagit : " + texte : texte);
        });
    }

    @Override
    public void evenement(String type, Map<String, Object> d) {
        surEdt(() -> {
            switch (type) {
                case "PARTIE_LANCEE":
                    lblAttenteTitre.setText("La partie commence !");
                    lblAttenteInfo.setText("Thème : " + d.get("theme") + "   ·   " + d.get("total") + " question(s)");
                    btnPret.setVisible(false);
                    cartes.show(centre, ATTENTE);
                    journalChat.ajouter("QuizLive", Theme.ACCENT, "Nouvelle partie : " + d.get("theme"));
                    break;
                case "FIN":
                    afficherFin(d);
                    break;
                case "PARTIE_ARRETEE":
                    retourAttente("Partie arrêtée par l'animateur");
                    break;
                case "REINITIALISATION":
                    retourAttente("Nouvelle partie en préparation");
                    monScore = 0;
                    lblScore.setText("0 pts");
                    break;
                case "JOUEUR_REJOINT":
                    if (!java.util.Objects.equals(pseudo, d.get("pseudo"))) {
                        journalChat.ajouter("•", Theme.C_TCP, d.get("pseudo") + " a rejoint la partie");
                    }
                    break;
                case "JOUEUR_PARTI":
                    journalChat.ajouter("•", Theme.ERREUR, d.get("pseudo") + " a quitté la partie");
                    break;
                default:
                    break;
            }
        });
    }

    private void retourAttente(String titre) {
        questionCourante = null;
        lblAttenteTitre.setText(titre);
        lblAttenteInfo.setText("En attente du lancement de la partie par l'animateur...");
        lblCompte.setText(" ");
        btnPret.setVisible(true);
        btnPret.setEnabled(true);
        btnPret.setText("Je suis prêt !");
        cartes.show(centre, ATTENTE);
    }

    private void afficherFin(Map<String, Object> d) {
        List<String[]> top = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Object v = d.get("podium" + i);
            if (v != null) {
                top.add(v.toString().split(":"));
            }
        }
        podium.maj(top, pseudo);
        lblFin.setText("Vous terminez " + monRang + (monRang == 1 ? "er" : "e") + " sur "
                + dernierClassement.size() + " avec " + monScore + " points");
        questionCourante = null;
        cartes.show(centre, FIN);
    }

    @Override
    public void lobby(int prets, int connectes) {
        surEdt(() -> lblPrets.setText(prets + " / " + connectes + " joueur(s) prêt(s)"));
    }

    @Override
    public void compteARebours(int n) {
        surEdt(() -> {
            cartes.show(centre, ATTENTE);
            lblCompte.setText(String.valueOf(n));
        });
    }

    @Override
    public void latence(long ms) {
        surEdt(() -> barreEtat.etat("TCP", true, "ping " + ms + " ms"));
    }

    @Override
    public void connexionPerdue(String techno, String message) {
        surEdt(() -> {
            barreEtat.etat(techno, false, "déconnecté");
            JOptionPane.showMessageDialog(this, message, "Connexion perdue (" + techno + ")",
                    JOptionPane.WARNING_MESSAGE);
        });
    }

    // =====================================================================
    //  Podium
    // =====================================================================

    private static final class Podium extends JComponent {
        private List<String[]> top = new ArrayList<>();
        private String moi;

        void maj(List<String[]> top, String moi) {
            this.top = top;
            this.moi = moi;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Widgets.lisser(g);
            int[] ordre = {1, 0, 2};               // 2e à gauche, 1er au centre, 3e à droite
            int[] hauteurs = {150, 200, 110};
            Color[] couleurs = {Theme.ARGENT, Theme.OR, Theme.BRONZE};
            int largeur = 150;
            int x0 = (getWidth() - 3 * largeur - 2 * 16) / 2;
            int bas = getHeight() - 10;
            for (int k = 0; k < 3; k++) {
                int rang = ordre[k];
                int x = x0 + k * (largeur + 16);
                int h = hauteurs[k];
                g.setColor(couleurs[k]);
                g.fillRoundRect(x, bas - h, largeur, h, 16, 16);
                g.setColor(Theme.FOND);
                g.setFont(Theme.police(40, true));
                String r = String.valueOf(rang + 1);
                FontMetrics fm = g.getFontMetrics();
                g.drawString(r, x + (largeur - fm.stringWidth(r)) / 2, bas - h + 52);
                if (rang < top.size()) {
                    String nom = top.get(rang)[0];
                    g.setFont(Theme.police(17, true));
                    g.setColor(nom.equals(moi) ? Theme.ACCENT : Theme.TEXTE);
                    fm = g.getFontMetrics();
                    g.drawString(nom, x + (largeur - fm.stringWidth(nom)) / 2, bas - h - 30);
                    String s = top.get(rang)[1] + " pts";
                    g.setFont(Theme.police(14, false));
                    g.setColor(Theme.TEXTE_DOUX);
                    fm = g.getFontMetrics();
                    g.drawString(s, x + (largeur - fm.stringWidth(s)) / 2, bas - h - 10);
                }
            }
            g.dispose();
        }
    }

    public static void main(String[] args) {
        Theme.installer();
        SwingUtilities.invokeLater(() -> new PlayerFrame().setVisible(true));
    }
}
