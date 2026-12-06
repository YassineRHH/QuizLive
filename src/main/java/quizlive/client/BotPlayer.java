package quizlive.client;

import java.util.Random;

/**
 * Joueurs automatiques (console), utiles pour tester ou faire une démonstration
 * avec beaucoup de joueurs sans ouvrir beaucoup de fenêtres.
 *
 * Lancement : java -cp QuizLive.jar quizlive.client.BotPlayer 5 [hote]
 * Chaque bot est un vrai client : RMI (inscription), JMS (questions, réponses), TCP (synchro).
 */
public class BotPlayer {

    private static final String[] NOMS = {"Ines", "Sami", "Rania", "Karim", "Lina", "Omar", "Nour", "Youssef", "Sarra", "Amine"};

    public static void main(String[] args) throws Exception {
        int nb = args.length > 0 ? Integer.parseInt(args[0]) : 3;
        String host = args.length > 1 ? args[1] : System.getProperty("quizlive.host", "localhost");
        for (int i = 0; i < nb; i++) {
            String nom = NOMS[i % NOMS.length] + (i >= NOMS.length ? String.valueOf(i) : "") + "_bot";
            demarrerBot(host, nom, new Random());
            Thread.sleep(300);
        }
        Thread.currentThread().join(); // garder les bots en vie
    }

    static void demarrerBot(String host, String nom, Random hasard) throws Exception {
        QuizClient client = new QuizClient(host);
        client.ajouterEcouteur(new QuizListener() {
            @Override
            public void question(QuestionInfo q) {
                if (q.finAt < System.currentTimeMillis()) {
                    return;
                }
                // Répond après un délai aléatoire, avec 60 % de chances de... viser juste au hasard
                Thread t = new Thread(() -> {
                    try {
                        Thread.sleep(1000 + hasard.nextInt(Math.max(1, q.duree * 600)));
                        client.envoyerReponse(q.id, hasard.nextInt(4));
                    } catch (Exception ignored) {
                        // bot
                    }
                });
                t.setDaemon(true);
                t.start();
            }

            @Override
            public void resultat(int questionId, boolean correct, int points, int bonusSerie, int score, int serie) {
                System.out.println("[" + nom + "] " + (correct ? "correct +" + points : "faux") + " -> " + score + " pts");
            }

            @Override
            public void connexionPerdue(String technologie, String message) {
                System.out.println("[" + nom + "] connexion perdue (" + technologie + ") : " + message);
            }
        });
        client.connecterJoueur(nom);
        client.signalerPret();
        System.out.println("[" + nom + "] connecté et prêt");
    }
}
