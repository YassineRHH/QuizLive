package quizlive.server;

import quizlive.common.Question;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Banque de questions en mémoire, partagée entre les threads RMI
 * (l'animateur peut ajouter des questions pendant qu'une partie tourne) :
 * toutes les méthodes sont donc synchronized.
 */
public class QuestionBank {

    public static final String TOUS = "Tous";

    private final List<Question> questions = new ArrayList<>();
    private int prochainId = 1;

    public QuestionBank() {
        chargerQuestionsParDefaut();
    }

    public synchronized int ajouter(Question q) {
        q.setId(prochainId++);
        questions.add(q);
        return q.getId();
    }

    /** Thèmes avec le nombre de questions, ex : "DAR (10)". */
    public synchronized List<String> getThemes() {
        Map<String, Integer> nb = new LinkedHashMap<>();
        for (Question q : questions) {
            nb.merge(q.getTheme(), 1, Integer::sum);
        }
        List<String> themes = new ArrayList<>();
        themes.add(TOUS + " (" + questions.size() + ")");
        nb.forEach((t, n) -> themes.add(t + " (" + n + ")"));
        return themes;
    }

    public synchronized List<Question> getQuestions(String theme) {
        String t = nettoyerTheme(theme);
        List<Question> res = new ArrayList<>();
        for (Question q : questions) {
            if (TOUS.equals(t) || q.getTheme().equalsIgnoreCase(t)) {
                res.add(q);
            }
        }
        return res;
    }

    /** Tire au hasard nb questions du thème demandé. */
    public synchronized List<Question> tirer(String theme, int nb) {
        List<Question> res = getQuestions(theme);
        Collections.shuffle(res);
        return new ArrayList<>(res.subList(0, Math.min(nb, res.size())));
    }

    /** Enlève le compteur affiché, ex : "DAR (10)" -> "DAR". */
    public static String nettoyerTheme(String theme) {
        if (theme == null || theme.isBlank()) {
            return TOUS;
        }
        int i = theme.lastIndexOf(" (");
        return (i > 0 ? theme.substring(0, i) : theme).trim();
    }

    private void q(String theme, String enonce, int bonne, int duree, String... choix) {
        ajouter(new Question(theme, enonce, choix, bonne, duree));
    }

    private void chargerQuestionsParDefaut() {
        String dar = "DAR";
        q(dar, "Quel protocole fonctionne en mode non connecté ?", 1, 20,
                "TCP", "UDP", "HTTP", "FTP");
        q(dar, "Quelle interface doit étendre une interface distante RMI ?", 1, 20,
                "Serializable", "java.rmi.Remote", "Runnable", "Cloneable");
        q(dar, "Quel est le port par défaut de l'annuaire rmiregistry ?", 1, 15,
                "8080", "1099", "61616", "900");
        q(dar, "Un Topic JMS correspond au modèle...", 1, 20,
                "Point à point", "Publish / Subscribe", "Requête / réponse", "Client lourd");
        q(dar, "Avec une Queue JMS, un message est consommé par...", 1, 20,
                "Tous les abonnés", "Un seul consommateur", "Aucun consommateur", "Le producteur");
        q(dar, "En CORBA, quel langage sert à décrire les interfaces ?", 1, 15,
                "XML", "IDL", "WSDL", "UML");
        q(dar, "Quelle méthode met un ServerSocket en attente d'un client ?", 1, 15,
                "listen()", "accept()", "connect()", "receive()");
        q(dar, "Quelle classe représente un paquet UDP en Java ?", 2, 15,
                "Socket", "ServerSocket", "DatagramPacket", "URLConnection");
        q(dar, "Quelle opération JNDI retrouve un objet à partir de son nom ?", 1, 15,
                "bind", "lookup", "rebind", "unbind");
        q(dar, "Quel est le port par défaut du broker ActiveMQ (OpenWire) ?", 2, 15,
                "1099", "5555", "61616", "8161");

        String java = "Java";
        q(java, "Quel mot-clé protège une section critique entre threads ?", 0, 15,
                "synchronized", "volatile", "static", "final");
        q(java, "Quelle méthode démarre réellement un nouveau thread ?", 1, 15,
                "run()", "start()", "init()", "execute()");
        q(java, "Quelle interface permet d'envoyer un objet dans un ObjectOutputStream ?", 2, 20,
                "Comparable", "Runnable", "Serializable", "Iterable");
        q(java, "Quelle collection n'accepte pas de doublons ?", 1, 15,
                "List", "Set", "ArrayList", "Deque");
        q(java, "Quelle classe lit un flux texte ligne par ligne ?", 3, 15,
                "Scanner.nextInt", "DataInputStream", "FileOutputStream", "BufferedReader");
        q(java, "Valeur par défaut d'un attribut de type int ?", 0, 10,
                "0", "null", "-1", "1");

        String tn = "Tunisie";
        q(tn, "Quelle est la capitale de la Tunisie ?", 0, 10,
                "Tunis", "Sfax", "Sousse", "Bizerte");
        q(tn, "Quelle ville est surnommée « la capitale du Sud » ?", 2, 15,
                "Gabès", "Tozeur", "Sfax", "Gafsa");
        q(tn, "Quelle est la monnaie de la Tunisie ?", 1, 10,
                "Le franc", "Le dinar", "Le dirham", "La livre");
        q(tn, "Dans quelle ville se trouve le célèbre amphithéâtre romain ?", 3, 15,
                "Kairouan", "Monastir", "Nabeul", "El Jem");
        q(tn, "Quelle est la plus grande île de Tunisie ?", 0, 15,
                "Djerba", "Kerkennah", "Zembra", "La Galite");
        q(tn, "Le Chott el-Jérid est...", 2, 15,
                "Une montagne", "Un fleuve", "Un lac salé", "Une forêt");
    }
}
