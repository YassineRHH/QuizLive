# QuizLive : quiz multijoueur réparti en temps réel

> Mini-projet **Développement d'applications réparties** - LSI 3, Faculté des Sciences de Sfax (2026-2027)
> Binôme : **Ahmed Salah** et **Yassine Rahmouni**

QuizLive est un jeu de quiz multijoueur, inspiré de Kahoot. Un **animateur** lance une partie : chaque question s'affiche **en même temps** chez tous les **joueurs** connectés. Chacun répond le plus vite possible, et le **classement est mis à jour en direct** après chaque question.

L'application combine **quatre technologies réparties vues en cours**. Chacune a un rôle précis, choisi pour ses points forts :

| Technologie | Rôle dans QuizLive | Pourquoi ce choix |
|---|---|---|
| **JMS (ActiveMQ)** | Diffusion des questions, collecte des réponses, classement, chat, événements | Communication **asynchrone** de 1 vers N : le serveur publie sans connaître les joueurs un par un |
| **RMI** | Inscription, gestion de la banque de questions, lancement et arrêt de la partie, classement | Appels **synchrones** : on a besoin d'une réponse immédiate (« pseudo déjà pris », « code incorrect ») |
| **JNDI** | Publication (`rebind`) et recherche (`lookup`) du service RMI dans l'annuaire | Les clients trouvent le service **par son nom**, sans dépendre de la classe d'implémentation |
| **Sockets TCP** | Session de synchronisation : présence, joueurs prêts, compte à rebours, chrono officiel | Connexion **permanente** : détection immédiate des déconnexions et horloge commune |

Une **interface graphique Swing** est fournie pour le joueur et pour l'animateur, dans un style **« plateau de jeu télévisé »** : fond bleu nuit avec un projecteur, cadres hexagonaux bordés d'or, réponses A / B / C / D, chrono circulaire, et bonne réponse qui s'allume en vert à la révélation. Tous les éléments sont dessinés à la main avec `Graphics2D`.

---

## Sommaire
1. [Fonctionnalités](#1-fonctionnalités)
2. [Architecture](#2-architecture)
3. [Déroulement d'une partie](#3-déroulement-dune-partie)
4. [Détail des technologies](#4-détail-des-technologies)
5. [Structure du projet](#5-structure-du-projet)
6. [Installation et lancement](#6-installation-et-lancement)
7. [Captures d'écran](#7-captures-décran)
8. [Qualité du code : threads, synchronisation, exceptions](#8-qualité-du-code--threads-synchronisation-exceptions)
9. [Répartition du travail](#9-répartition-du-travail)
10. [Pistes d'amélioration](#10-pistes-damélioration)

---

## 1. Fonctionnalités

**Joueur**
- Inscription avec un pseudo (vérification d'unicité par RMI).
- Salle d'attente avec le bouton « Je suis prêt » et le nombre de joueurs prêts.
- Compte à rebours commun **3, 2, 1**, puis questions à 4 choix avec un chrono synchronisé sur le serveur.
- **Bonus de rapidité** : une bonne réponse rapporte 500 points, plus jusqu'à 500 points selon la vitesse.
- **Bonus de série** : +100 points par bonne réponse consécutive (jusqu'à +300), signalé par ★ dans le classement.
- Écran de révélation : bonne réponse, points gagnés et **répartition des réponses** de tous les joueurs.
- **Classement en direct**, **chat** et **réactions rapides** (Bravo !, Wow !...) entre joueurs.
- **Arrivée en cours de partie** : un joueur qui se connecte pendant une question la reçoit immédiatement.
- Podium de fin de partie.

**Animateur** (protégé par un code, `DAR2026` par défaut)
- Choix du thème (DAR, Java, Tunisie ou Tous) et du nombre de questions.
- Lancement, arrêt et remise à zéro des scores.
- **Ajout de nouvelles questions** pendant l'exécution, et consultation de la banque de questions.
- Écran de projection : question en cours, progression des réponses reçues, répartition des choix.
- **Journal réseau** : chaque échange est affiché avec sa technologie (RMI, JMS, TCP).

**Serveur**
- Broker ActiveMQ **embarqué** (aucune installation séparée).
- Journal console avec la technologie utilisée à chaque étape : `[RMI]`, `[JNDI]`, `[JMS]`, `[TCP]`, `[JEU]`.
- Détection des joueurs déconnectés (battement de cœur TCP) et passage direct à la réponse quand tout le monde a répondu.

---

## 2. Architecture

![Architecture de QuizLive](captures/00_architecture.png)

Version détaillée (diagramme Mermaid) :

```mermaid
flowchart LR
    subgraph Serveur["Serveur QuizLive (une seule JVM)"]
        direction TB
        B[("Broker ActiveMQ<br/>embarqué :61616")]
        RMI["QuizServiceImpl<br/>(objet RMI)"]
        REG[("Annuaire RMI :1099<br/>accès via JNDI")]
        SYNC["SyncServer<br/>TCP :5555<br/>1 thread par joueur"]
        GE["GameEngine<br/>(thread du jeu)"]
        DATA["QuestionBank<br/>PlayerRegistry"]
        RMI --> GE
        GE --> DATA
        RMI --> DATA
        SYNC --> GE
        RMI -. rebind .-> REG
        GE <--> B
    end

    subgraph J["Joueur (Swing) x N"]
        PJ[PlayerFrame]
    end
    subgraph A["Animateur (Swing)"]
        HF[HostFrame]
    end

    PJ -- "RMI : inscrire()" --> RMI
    PJ -. "JNDI : lookup(QuizService)" .-> REG
    PJ <-- "TCP : HELLO, READY, PING / COUNTDOWN, TICK" --> SYNC
    PJ -- "JMS Queue : quiz.reponses" --> B
    B -- "JMS Topics : questions, événements,<br/>classement, chat, résultats (sélecteur)" --> PJ

    HF -- "RMI : lancerPartie(), ajouterQuestion()" --> RMI
    HF -. "JNDI : lookup" .-> REG
    B -- "JMS Topics" --> HF
```

### Pourquoi plusieurs technologies ?

Chaque technologie résout un problème différent :

- **JMS** sert à ce qui est **diffusé** et **asynchrone**. Une question doit arriver chez 30 joueurs en même temps. Avec RMI, le serveur devrait appeler 30 clients un par un et connaître leurs adresses. Avec un **Topic**, il publie un seul message et le broker le distribue. À l'inverse, les réponses vont dans une **Queue** : chacune est consommée **une seule fois** par le serveur (modèle point à point).
- **RMI** sert aux **commandes** qui attendent une réponse : l'inscription doit dire tout de suite si le pseudo est pris, et le lancement doit dire si le code est correct ou si une partie est déjà en cours. C'est un appel de méthode classique, avec ses exceptions (`QuizException`).
- **JNDI** découple les clients du serveur : ils cherchent un **nom** (`QuizService`) dans l'annuaire, comme dans le TP5.
- **TCP** donne une **connexion permanente** par joueur. JMS et RMI ne disent pas si un joueur est toujours là. Le socket, si : un battement de cœur toutes les 2 s, et un timeout au-delà de 6 s. Le serveur y envoie aussi le **chrono officiel** (`TICK`), pour que tous les joueurs voient le même temps restant.

---

## 3. Déroulement d'une partie

```mermaid
sequenceDiagram
    autonumber
    participant J as Joueur
    participant S as Serveur
    participant B as Broker JMS
    participant A as Animateur

    J->>S: JNDI lookup("QuizService") + RMI inscrire("Ahmed")
    S-->>J: "Bienvenue Ahmed !"
    J->>B: abonnement aux Topics (+ sélecteur pseudo='Ahmed')
    J->>S: TCP : HELLO Ahmed / READY
    S-->>J: TCP : WELCOME, LOBBY 1 1
    A->>S: RMI lancerPartie("DAR", 5, code)
    S-->>J: TCP : COUNTDOWN 3, 2, 1
    loop pour chaque question
        S->>B: Topic quiz.questions : question
        B-->>J: question
        B-->>A: question
        S-->>J: TCP : TICK id 20, 19, 18...
        J->>B: Queue quiz.reponses : {pseudo, id, choix}
        B-->>S: réponse (MessageListener)
        S->>B: Topic quiz.resultats (propriété pseudo)
        B-->>J: résultat personnel (filtré par sélecteur)
        S->>B: Topic quiz.evenements : REVELATION + répartition
        S->>B: Topic quiz.classement
        B-->>J: révélation + classement
        B-->>A: révélation + classement
    end
    S->>B: Topic quiz.evenements : FIN (podium)
```

---

## 4. Détail des technologies

### 4.1 JMS : ActiveMQ (le cœur du jeu)

Le serveur démarre un **broker ActiveMQ embarqué** (`BrokerService`, comme dans le TP7) sur le port `61616`.

| Destination | Type | Producteur | Consommateurs | Contenu |
|---|---|---|---|---|
| `quiz.questions` | Topic | serveur | joueurs, animateur | question, 4 propositions, durée, heure de fin |
| `quiz.reponses` | **Queue** | joueurs | **serveur uniquement** | pseudo, n° de question, choix |
| `quiz.resultats` | Topic + **sélecteur** | serveur | chaque joueur reçoit **seulement le sien** | correct ?, points, bonus, score, série |
| `quiz.evenements` | Topic | serveur | joueurs, animateur | PARTIE_LANCEE, REVELATION, JOUEUR_REJOINT, FIN... |
| `quiz.classement` | Topic | serveur | joueurs, animateur | classement complet |
| `quiz.chat` | Topic | joueurs | tout le monde | messages et réactions |

**Points avancés :**
- **Topic et Queue** : la diffusion d'une question est un **publish/subscribe** (tous la reçoivent). Une réponse passe par du **point à point** (un seul consommateur la traite).
- **Sélecteur JMS** : le serveur met le pseudo en **propriété** du message (`setStringProperty("pseudo", ...)`). Chaque joueur s'abonne avec le sélecteur `pseudo = 'Ahmed'`, et c'est **le broker** qui filtre.
- **Consommateur rétroactif** : le broker est configuré avec une politique `LastImageSubscriptionRecoveryPolicy`, et les clients s'abonnent à `quiz.questions?consumer.retroactive=true`. Un joueur qui arrive **pendant** une question reçoit donc immédiatement la question en cours.
- **Réception asynchrone** : tous les consommateurs utilisent un `MessageListener`.
- **Messages non persistants** (`DeliveryMode.NON_PERSISTENT`) : c'est un jeu en direct, inutile d'écrire sur disque.
- **`MapMessage`** : données typées (`getInt`, `getString`, `getLong`), ce qui évite de sérialiser des objets Java dans le broker.

### 4.2 RMI + JNDI : la logique de gestion

Interface distante `quizlive.common.IQuizService` (elle étend `java.rmi.Remote`) :

```java
String inscrire(String pseudo)                                   throws RemoteException, QuizException;
List<ScoreEntry> getClassement()                                 throws RemoteException;
String getEtatPartie()                                           throws RemoteException;
boolean verifierAnimateur(String code)                           throws RemoteException;
List<String> getThemes()                                         throws RemoteException;
List<Question> getQuestions(String theme)                        throws RemoteException;
int ajouterQuestion(Question q, String code)                     throws RemoteException, QuizException;
void lancerPartie(String theme, int nbQuestions, String code)    throws RemoteException, QuizException;
void arreterPartie(String code)                                  throws RemoteException, QuizException;
void reinitialiserScores(String code)                            throws RemoteException, QuizException;
```

- `Question` et `ScoreEntry` sont des objets **Serializable** échangés par RMI.
- `QuizException` est une exception métier transmise au client (« pseudo déjà pris », « code incorrect », « partie déjà en cours »...).
- **Côté serveur :** `LocateRegistry.createRegistry(1099)`, puis `new InitialContext().rebind("QuizService", service)`. Le fichier `src/main/resources/jndi.properties` indique la fabrique `RegistryContextFactory` et l'URL `rmi://localhost:1099`.
- **Côté client :** `InitialContext` avec l'URL `rmi://<hôte>:1099`, puis `lookup("QuizService")`.

### 4.3 Sockets TCP : la synchronisation des joueurs

`SyncServer` est un **serveur TCP multi-threads** (comme dans le TP3) sur le port `5555`, avec **un thread par joueur**. Le protocole est textuel, une commande par ligne (`quizlive.common.SyncProtocol`) :

| Sens | Commande | Rôle |
|---|---|---|
| Client vers serveur | `HELLO pseudo` | ouvre la session (le pseudo doit être inscrit par RMI) |
| Client vers serveur | `READY` | le joueur est prêt |
| Client vers serveur | `PING` | battement de cœur toutes les 2 s |
| Client vers serveur | `BYE` | départ volontaire |
| Serveur vers client | `WELCOME` / `ERROR msg` | acceptation ou refus de la session |
| Serveur vers client | `LOBBY prêts total` | état de la salle d'attente |
| Serveur vers client | `COUNTDOWN n` | compte à rebours commun |
| Serveur vers client | `TICK id secondes` | **chrono officiel**, chaque seconde |
| Serveur vers client | `TIMEUP id` | fin du temps de réponse |
| Serveur vers client | `PONG` | réponse au PING (le client affiche la latence) |

Un joueur qui n'envoie plus de `PING` pendant 6 s déclenche une `SocketTimeoutException` : il est marqué déconnecté, et un événement `JOUEUR_PARTI` est publié par JMS.

---

## 5. Structure du projet

```
QuizLive/
├── pom.xml                         dépendances ActiveMQ + JAR exécutable (maven-shade)
├── README.md
├── captures/                       captures d'écran
└── src/main/
    ├── resources/jndi.properties   configuration JNDI (annuaire RMI)
    └── java/quizlive/
        ├── Launcher.java           point d'entrée unique du JAR
        ├── common/                 partagé client / serveur
        │   ├── IQuizService.java   interface distante RMI
        │   ├── Question.java       objet Serializable
        │   ├── ScoreEntry.java     objet Serializable
        │   ├── QuizException.java  exception métier
        │   ├── SyncProtocol.java   protocole TCP
        │   └── Config.java         ports et noms des destinations JMS
        ├── server/
        │   ├── QuizServer.java     démarrage : broker, RMI/JNDI, TCP
        │   ├── QuizServiceImpl.java   implémentation RMI
        │   ├── GameEngine.java     déroulement de la partie (thread dédié)
        │   ├── JmsBus.java         publication des Topics + écoute de la Queue
        │   ├── SyncServer.java     serveur TCP multi-threads
        │   ├── PlayerRegistry.java joueurs et scores (thread-safe)
        │   ├── QuestionBank.java   banque de 22 questions (thread-safe)
        │   └── Log.java            journal console
        └── client/
            ├── QuizClient.java     façade réseau (RMI + JMS + TCP)
            ├── QuizListener.java   callbacks des événements réseau
            ├── QuestionInfo.java
            ├── BotPlayer.java      joueurs automatiques (tests / démo)
            └── ui/
                ├── PlayerFrame.java    interface joueur
                ├── HostFrame.java      interface animateur
                ├── Widgets.java        composants dessinés (boutons, barres, podium...)
                └── Theme.java          couleurs et polices
```

L'organisation en **3 packages** sépare clairement les responsabilités :
- `common` est le **contrat** entre client et serveur ;
- `server` ne dépend d'aucune classe de `client`, et inversement ;
- l'interface graphique ne connaît que `QuizClient`, jamais JMS, RMI ou les sockets directement.

**Extensibilité :** pour ajouter un type d'événement, il suffit de publier un nouveau `type` sur `quiz.evenements` et de le traiter dans `evenement(...)`, sans modifier les autres classes.

---

## 6. Installation et lancement

### Prérequis
- **JDK 17 ou plus** (testé avec JDK 21)
- **Maven** (intégré à IntelliJ IDEA) : les dépendances ActiveMQ 5.19.1 sont téléchargées automatiquement.
- Ports libres : **61616** (JMS), **1099** (RMI), **5555** (TCP).

### Depuis IntelliJ IDEA
1. *File → Open*, puis choisir le dossier `QuizLive` (le `pom.xml` est détecté).
2. Lancer dans l'ordre :
   1. `quizlive.server.QuizServer` : le **serveur** (attendre « Serveur prêt ») ;
   2. `quizlive.client.ui.HostFrame` : l'**animateur** (code `DAR2026`) ;
   3. `quizlive.client.ui.PlayerFrame` : un **joueur**, à lancer plusieurs fois.
      Pour cela : *Run → Edit Configurations → Modify options → Allow multiple instances*.
3. *(Optionnel)* `quizlive.client.BotPlayer` avec l'argument `5` : ajoute 5 joueurs automatiques.

### En ligne de commande (JAR exécutable)
```bash
mvn package                                   # crée target/QuizLive.jar
java -jar target/QuizLive.jar                 # fenêtre de choix : Serveur / Joueur / Animateur
java -jar target/QuizLive.jar serveur
java -jar target/QuizLive.jar animateur
java -jar target/QuizLive.jar joueur
java -jar target/QuizLive.jar bots 5
```

### Sur plusieurs machines (réseau local)
1. Sur la machine serveur, récupérer son adresse IPv4 (`ipconfig`), par exemple `192.168.1.15`.
2. Lancer le serveur avec cette adresse, pour que RMI annonce la bonne IP aux clients :
   ```bash
   java -Dquizlive.host=192.168.1.15 -jar QuizLive.jar serveur
   ```
3. Sur les autres machines, lancer `joueur` ou `animateur` et saisir `192.168.1.15` dans « Adresse du serveur ».
4. Autoriser les ports 61616, 1099 et 5555 dans le pare-feu de la machine serveur.

> Le code animateur peut être changé avec `-Dquizlive.code=MonCode` au lancement du serveur.

---

## 7. Captures d'écran

**Connexion du joueur** : adresse du serveur et pseudo (inscription RMI).
![Connexion](captures/01_connexion_joueur.png)

**Question en cours** : chrono synchronisé par TCP, classement et chat diffusés par JMS, état des 3 technologies en bas.
![Question](captures/02_question_joueur.png)

**Arrivée en cours de partie** : Yassine se connecte pendant la question 1 et la reçoit immédiatement (consommateur JMS rétroactif).
![Joueur en retard](captures/03_joueur_en_retard.png)

**Révélation côté joueur** : points gagnés (avec bonus de rapidité) et répartition des réponses.
![Révélation joueur](captures/04_revelation_joueur.png)

**Écran animateur pendant une question** : réponses reçues en direct et journal réseau RMI / JMS / TCP.
![Animateur question](captures/05_animateur_question.png)

**Révélation côté animateur** : bonne réponse mise en évidence et statistiques.
![Animateur révélation](captures/06_animateur_revelation.png)

**Fin de partie** : podium.
![Podium](captures/07_podium.png)

**Journal du serveur** (extrait) :
```
00:54:30 [JMS] Broker ActiveMQ embarqué démarré sur tcp://0.0.0.0:61616
00:54:30 [RMI] Annuaire RMI démarré sur le port 1099
00:54:30 [JNDI] Service publié sous le nom « QuizService » (rmi://localhost:1099)
00:54:30 [TCP] Serveur de synchronisation en écoute sur le port 5555
00:54:40 [RMI] inscrire("Ahmed") depuis 127.0.0.1
00:54:41 [TCP] Ahmed connecté depuis 127.0.0.1:45918 (4 joueur(s) en ligne)
00:54:46 [RMI] lancerPartie(DAR (10), 3) depuis 127.0.0.1
00:54:49 [JMS] Topic quiz.questions <- question 1/3 : Quel protocole fonctionne en mode non connecté ?
00:54:51 [RMI] inscrire("Yassine") depuis 127.0.0.1
00:54:54 [JMS] Queue quiz.reponses -> Ahmed a choisi 2 (correct, +886)
00:55:09 [JEU] Révélation : « UDP » - 4/4 bonne(s) réponse(s)
```

---

## 8. Qualité du code : threads, synchronisation, exceptions

**Threads du serveur :**
- le **thread principal** démarre les services ;
- le **thread `moteur-de-jeu`** déroule la partie (questions, chrono, révélations) ;
- **un thread TCP par joueur**, plus le thread qui accepte les connexions ;
- les **threads RMI** exécutent les appels distants ;
- le **thread JMS** du `MessageListener` reçoit les réponses.

**Synchronisation :**
- `PlayerRegistry` et `QuestionBank` sont des ressources partagées : toutes leurs méthodes sont `synchronized`.
- L'état de la question en cours (`GameEngine`) est protégé par un verrou `lock`. Le thread du jeu attend avec `lock.wait(...)`, et le thread JMS le réveille avec `notifyAll()` quand tous les joueurs ont répondu. On passe alors directement à la révélation.
- L'ordre de prise des verrous est toujours le même (`lock` puis `PlayerRegistry`), ce qui évite les interblocages.
- Une `Session` JMS n'est pas thread-safe : une session est dédiée à l'envoi (méthodes `synchronized`), une autre à la réception.
- Les sessions TCP sont stockées dans une `CopyOnWriteArrayList`, ce qui permet de diffuser pendant que des joueurs se connectent ou se déconnectent.
- **Côté Swing :** les callbacks réseau repassent sur l'EDT (`SwingUtilities.invokeLater`), et les appels RMI se font dans des `SwingWorker`, sans jamais bloquer l'interface. Les événements reçus **pendant** la connexion sont mis en attente, puis rejoués quand l'écran est prêt.

**Exceptions et robustesse :**
- Une exception métier `QuizException` est transmise par RMI au client et affichée à l'utilisateur.
- Validation des entrées côté client (formulaire de question) **et** côté serveur (pseudo, nombre de questions, code).
- Les réponses **en double**, **tardives** ou pour une **question terminée** sont ignorées par le serveur.
- Les déconnexions (timeout TCP, `ExceptionListener` JMS) sont détectées et affichées dans la barre d'état.
- Arrêt propre du serveur grâce à un *shutdown hook* : fermeture du TCP, de JMS et du broker.

---

## 9. Répartition du travail

| Membre | Partie | Contenu |
|---|---|---|
| **Ahmed Salah** | Serveur et middleware | `common/*`, `server/*` : broker JMS, service RMI/JNDI, serveur TCP, moteur de jeu, scores |
| **Yassine Rahmouni** | Client et interfaces | `client/*`, `client/ui/*` : façade réseau, interfaces joueur et animateur, bots de test |
| Les deux | Intégration | tests de bout en bout, README, capsule vidéo |

L'historique des commits GitHub reflète cette répartition.

---

## 10. Pistes d'amélioration
- Persistance des questions et des scores dans une base de données (JDBC).
- Plusieurs salles de jeu en parallèle (un Topic par salle, avec un sélecteur `salle = 'X'`).
- Sécurisation des échanges : SSL sur le broker (`ssl://`) et sur RMI.
- Déploiement du serveur dans un conteneur Docker.
