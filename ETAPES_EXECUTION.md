# Étapes d’exécution de QuizLive

Ce document décrit comment compiler et lancer QuizLive, puis démarrer une partie.

## 1. Prérequis

- JDK 17 ou supérieur (le projet cible Java 17).
- Maven installé, ou Maven intégré à IntelliJ IDEA.
- Les ports `61616` (ActiveMQ/JMS), `1099` (RMI/JNDI) et `5555` (TCP) disponibles.

Le broker ActiveMQ est intégré au serveur : il n’est pas nécessaire de le démarrer séparément.

## 2. Ouvrir et compiler le projet

### Avec IntelliJ IDEA

1. Ouvrir le dossier qui contient `pom.xml`.
2. Accepter l’importation du projet Maven et attendre le téléchargement des dépendances.
3. Vérifier que le projet utilise un JDK 17 ou supérieur.

### En ligne de commande

Depuis le dossier du projet, exécuter :

```bash
mvn clean package
```

Le JAR exécutable est créé sous `target/QuizLive.jar`.

## 3. Démarrer les composants

### Option A — Avec IntelliJ IDEA

Lancer les classes suivantes dans des exécutions distinctes et dans cet ordre :

1. `quizlive.server.QuizServer` — attendre le message indiquant que le serveur est prêt.
2. `quizlive.client.ui.HostFrame` — ouvre l’interface animateur. Le code par défaut est `DAR2026`.
3. `quizlive.client.ui.PlayerFrame` — lancer une instance par joueur. Pour lancer plusieurs fenêtres depuis IntelliJ, autoriser les instances multiples dans la configuration d’exécution.

Facultatif : lancer `quizlive.client.BotPlayer` avec l’argument `5` pour ajouter cinq joueurs automatiques.

### Option B — Avec le JAR

Démarrer le serveur dans un terminal :

```bash
java -jar target/QuizLive.jar serveur
```

Dans d’autres terminaux, démarrer l’animateur et un ou plusieurs joueurs :

```bash
java -jar target/QuizLive.jar animateur
java -jar target/QuizLive.jar joueur
```

Pour ajouter cinq joueurs automatiques :

```bash
java -jar target/QuizLive.jar bots 5
```

Sans argument, le JAR affiche une fenêtre qui permet de choisir le rôle à lancer :

```bash
java -jar target/QuizLive.jar
```

## 4. Jouer une partie

1. Dans chaque fenêtre joueur, renseigner l’adresse du serveur (sur le même ordinateur : `localhost`) et un pseudo unique, puis se connecter.
2. Chaque joueur indique qu’il est prêt dans la salle d’attente.
3. Dans l’interface animateur, choisir le thème et le nombre de questions, puis lancer la partie avec le code animateur.
4. Les joueurs répondent aux questions avant la fin du chronomètre.
5. Consulter la révélation et le classement après chaque question. Le podium s’affiche à la fin de la partie.

## 5. Lancer sur plusieurs machines du réseau local

1. Sur la machine qui héberge le serveur, relever son adresse IPv4 (par exemple avec `ipconfig` sous Windows).
2. Démarrer le serveur en lui indiquant cette adresse. Exemple :

   ```bash
   java -Dquizlive.host=192.168.1.15 -jar target/QuizLive.jar serveur
   ```

3. Sur chaque client, lancer `joueur` ou `animateur`, puis saisir l’adresse IPv4 du serveur dans le champ d’adresse.
4. Autoriser les ports TCP `61616`, `1099` et `5555` dans le pare-feu de la machine serveur.

Pour changer le code animateur, ajouter la propriété JVM `-Dquizlive.code=MonCode` au lancement du serveur :

```bash
java -Dquizlive.code=MonCode -jar target/QuizLive.jar serveur
```

## 6. Arrêt

Fermer les fenêtres client et animateur, puis arrêter le serveur avec `Ctrl+C` dans son terminal (ou fermer sa fenêtre). Le serveur ferme ses services réseau à l’arrêt.

## Dépannage rapide

- **Le serveur ne démarre pas** : vérifier que les ports `61616`, `1099` et `5555` sont libres.
- **Le client ne se connecte pas** : vérifier que le serveur est démarré, que l’adresse saisie est correcte et que le pare-feu autorise les ports requis.
- **Le JAR est introuvable** : exécuter `mvn clean package` depuis le dossier contenant `pom.xml`, puis vérifier `target/QuizLive.jar`.
