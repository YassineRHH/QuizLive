package quizlive;

import quizlive.client.BotPlayer;
import quizlive.client.ui.HostFrame;
import quizlive.client.ui.PlayerFrame;
import quizlive.client.ui.Theme;
import quizlive.client.ui.Widgets;
import quizlive.server.QuizServer;

import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/**
 * Point d'entrée unique du JAR.
 *
 *   java -jar QuizLive.jar              -> fenêtre de choix
 *   java -jar QuizLive.jar serveur
 *   java -jar QuizLive.jar joueur
 *   java -jar QuizLive.jar animateur
 *   java -jar QuizLive.jar bots 5
 */
public class Launcher {

    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0].toLowerCase() : "";
        switch (mode) {
            case "serveur":
            case "server":
                QuizServer.main(new String[0]);
                break;
            case "joueur":
                PlayerFrame.main(new String[0]);
                break;
            case "animateur":
                HostFrame.main(new String[0]);
                break;
            case "bots":
                BotPlayer.main(new String[]{args.length > 1 ? args[1] : "3"});
                break;
            default:
                Theme.installer();
                SwingUtilities.invokeLater(Launcher::choisir);
        }
    }

    private static void choisir() {
        JFrame f = new JFrame("QuizLive");
        f.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        JPanel fond = new Widgets.Fond(new GridBagLayout());
        fond.setBorder(Theme.marge(30, 40, 30, 40));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(6, 0, 6, 0);
        fond.add(new Widgets.Logo(40), c);
        JLabel sous = Theme.label("Que voulez-vous lancer ?", 15, false, Theme.TEXTE_DOUX);
        sous.setHorizontalAlignment(SwingConstants.CENTER);
        fond.add(sous, c);
        c.ipady = 12;
        c.insets = new Insets(8, 0, 4, 0);

        Widgets.Bouton serveur = new Widgets.Bouton("Serveur  (JMS + RMI/JNDI + TCP)", Theme.SURFACE_2);
        serveur.addActionListener(e -> {
            f.dispose();
            lancerServeurAvecConsole();
        });
        Widgets.Bouton joueur = new Widgets.Bouton("Joueur", Theme.ACCENT);
        joueur.setFont(Theme.police(16, true));
        joueur.addActionListener(e -> {
            f.dispose();
            new PlayerFrame().setVisible(true);
        });
        Widgets.Bouton animateur = new Widgets.Bouton("Animateur", Theme.BORDURE);
        animateur.addActionListener(e -> {
            f.dispose();
            new HostFrame().setVisible(true);
        });
        fond.add(serveur, c);
        fond.add(joueur, c);
        fond.add(animateur, c);
        f.setContentPane(fond);
        f.setSize(460, 420);
        f.setLocationRelativeTo(null);
        f.setVisible(true);
    }

    /** Lance le serveur et redirige son journal dans une fenêtre (utile sans console). */
    private static void lancerServeurAvecConsole() {
        JFrame f = new JFrame("QuizLive - Serveur");
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        JTextArea zone = new JTextArea();
        zone.setEditable(false);
        zone.setBackground(Theme.FOND);
        zone.setForeground(Theme.TEXTE);
        zone.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 13));
        zone.setBorder(Theme.marge(10, 12, 10, 12));
        f.add(new JScrollPane(zone), BorderLayout.CENTER);
        f.setSize(new Dimension(900, 520));
        f.setLocationRelativeTo(null);
        f.setVisible(true);

        PrintStream console = new PrintStream(new OutputStream() {
            private final StringBuilder ligne = new StringBuilder();
            private final java.io.ByteArrayOutputStream octets = new java.io.ByteArrayOutputStream();

            @Override
            public synchronized void write(int b) {
                octets.write(b);
                if (b == '\n') {
                    String t = octets.toString(StandardCharsets.UTF_8);
                    octets.reset();
                    ligne.setLength(0);
                    SwingUtilities.invokeLater(() -> {
                        zone.append(t);
                        zone.setCaretPosition(zone.getDocument().getLength());
                    });
                }
            }
        }, true, StandardCharsets.UTF_8);
        System.setOut(console);
        System.setErr(console);
        Thread t = new Thread(() -> QuizServer.main(new String[0]), "serveur");
        t.setDaemon(true);
        t.start();
    }
}
