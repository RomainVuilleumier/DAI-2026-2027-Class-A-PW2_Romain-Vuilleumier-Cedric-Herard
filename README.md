# Dactilo — Concours Dactylographique Multijoueur

**Auteurs :** Cédric Hérard & Romain Vuilleumier
---

## Présentation du projet

**Dactilo** est une application réseau client/serveur en ligne de commande (gérer par **Picocli** avec interface terminale interactive **Lanterna**) permettant à plusieurs joueurs de s'affronter en temps réel dans une course de vitesse et de précision de frappe au clavier.

### Fonctionnement général
1. Le client ouvre une connexion TCP avec le serveur et envoie la commande `JOIN` pour intégrer une salle d'attente (*lobby*).
2. Dès que le nombre requis de joueurs est atteint dans un *lobby*, le serveur déclenche simultanément le départ de la course (`START <texte>`).
3. Chaque joueur recopie le texte de référence dans son terminal. L'interface affiche en temps réel la vitesse en mots par minute (**WPM**), le taux de précision (**%**), la progression (**%**) et le temps écoulé (**s**).
4. Une fois le texte validé, le client soumet sa réponse (`COMMIT <texte>`) au serveur, qui vérifie la correspondance exacte et renvoie le classement final (`RESULT <position>`). À l'écran des résultats, le joueur peut appuyer sur `Entrée` pour rejoindre une nouvelle manche ou sur `Échap` pour quitter proprement.

---

## Spécification du protocole applicatif

La spécification complète du protocole applicatif (protocole de transport TCP, port par défaut `1234`, encodage `UTF-8`, délimitation des messages par `\n`, syntaxe des requêtes/réponses, codes d'erreur `ERROR 1` à `ERROR 4` et diagrammes de séquence de succès et d'erreurs) est disponible dans le Markdown du protocol applicatif :
**[Consulter la spécification du protocole (`ApplicationProtocol.md`)](./ApplicationProtocol.md)**

---

##  Compilation et tests (Maven)

Le projet utilise **Java 25** et **Maven**.

### Compiler le projet et générer le JAR

```bash
./mvnw clean package
```

Le JAR exécutable est généré dans `target/Dactilo-CHD-RMV-1.0-SNAPSHOT.jar`.

### Exécuter les tests unitaires JUnit

```bash
./mvnw test
```

---

## Utilisation en ligne de commande (CLI)

### Lancer le serveur (`server`)

Par défaut, le serveur écoute sur le port TCP **`1234`**, gère **`10`** *lobbies* de **`10`** joueurs maximum et charge les textes depuis `src/main/resources/dactilo.txt`.

```bash
java -jar target/Dactilo-CHD-RMV-1.0-SNAPSHOT.jar server \
  --tcp-port 1234 \
  --maxLobbies 10 \
  --playerperlobby 2 \
  --textfile src/main/resources/dactilo.txt
```

| Option | Valeur par défaut | Description |
| :--- | :--- | :--- |
| `--tcp-port` | `1234` | Port d'écoute TCP du serveur |
| `--maxLobbies` | `10` | Nombre maximal de salles de jeu gérées par le serveur |
| `--playerperlobby` | `10` | Nombre de joueurs requis pour démarrer une partie dans un *lobby* |
| `--textfile` | `src/main/resources/dactilo.txt` | Chemin vers le fichier contenant les textes à recopier (une ligne par *lobby*) |

### Lancer le client (`client`)

Par défaut, le client se connecte à **`localhost`** sur le port TCP **`1234`**.

```bash
java -jar target/Dactilo-CHD-RMV-1.0-SNAPSHOT.jar client \
  --host localhost \
  --tcp-port 1234 \
  --user Player1
```

Pour tester l'interface terminale en local sans démarrer de serveur :

```bash
java -jar target/Dactilo-CHD-RMV-1.0-SNAPSHOT.jar client --local --user LocalPlayer
```

| Option | Valeur par défaut | Description |
| :--- | :--- | :--- |
| `--host` | `localhost` | Adresse IP ou nom d'hôte du serveur |
| `--tcp-port` | `1234` | Port TCP du serveur |
| `--user` | `user-1234` | Pseudonyme affiché dans l'interface du joueur |
| `--local` | `false` | Lance une manche de démonstration locale sans connexion réseau |

#### Contrôles dans l'interface terminale (TUI)
* **Pendant la course :** frappe au clavier + `Backspace` pour corriger les erreurs.
* **À l'écran des résultats :** `Entrée` pour rejoindre une nouvelle partie sans quitter l'application.
* **À tout moment :** `Échap` (ou `EOF`) pour fermer proprement le terminal et la connexion réseau.

---
## Exécution avec Docker 

Un utilisateur n'a besoin que de **Docker** pour exécuter le serveur et les clients à partir de l'image publiée sur GHCR (ou construite localement).

### Construction de l'image Docker

```bash
docker build -t ghcr.io/<RomainVuilleumier>/dactilo:latest .
```
#### Ou si vous avez deja le Repository `DAI-2026-2027-Class-A-PW2_Romain-Vuilleumier-Cedric-Herard` en local et que vous voulez le build localement
```bash
docker build -t dactilo:local .
```

### Démarrer les Dockers
#### (remplacer `ghcr.io/<github-owner>/dactilo:latest` par `dactilo:local` si vous avez build l'image en local)
* ### Créer un réseau Docker dédié

```bash
docker network create dactilo-net
```
* ### Démarrer le serveur

```bash
docker run -d \
  --name dactilo-server \
  --network dactilo-net \
  -p 1234:1234/tcp \
  ghcr.io/<github-owner>/dactilo:latest \
  server --tcp-port 1234 --maxLobbies 10 --playerperlobby 2 --textfile /app/dactilo.txt
```

* ### Démarrer un ou plusieurs clients interactifs (dans des terminaux séparés)

L'option `-it` est indispensable pour l'interface terminale interactive Lanterna :

```bash
# Terminal 1 — Joueur 1
docker run -it --rm \
  --network dactilo-net \
  ghcr.io/<github-owner>/dactilo:latest \
  client --host dactilo-server --tcp-port 1234 --user Diva

# Terminal 2 — Joueur 2
docker run -it --rm \
  --network dactilo-net \
  ghcr.io/<github-owner>/dactilo:latest \
  client --host dactilo-server --tcp-port 1234 --user Hammond
```
* ### Nettoyage des conteneurs et du réseau

```bash
docker stop dactilo-server && docker rm dactilo-server
docker network rm dactilo-net
```

---

## Publication sur le GitHub Container Registry
Une image stockée uniquement sur votre machine n'est d'aucune utilité pour les autres. En la publiant sur `ghcr.io`, vous permettez à quiconque d'exécuter votre application, simplement en utilisant Docker.

1. Créez un jeton (token). Sur GitHub, accédez à **Settings > Developer settings > Personal access tokens > Tokens (classic)**, puis générez un jeton avec la portée (scope) `write:packages`. Copiez-le ; GitHub ne l'affichera qu'une seule fois.

2. Connectez-vous en utilisant votre nom d'utilisateur GitHub et le jeton comme mot de passe :
```bash
docker login ghcr.io -u <nom_utilisateur>
```
3. Étiquetez (tag) et publiez (push) l'image. Une image publiée dans un registre inclut son adresse dans son nom :
```bash
docker tag my-image ghcr.io/<nom_utilisateur>/my-image:1.0
docker push ghcr.io/<nom_utilisateur>/my-image:1.0
```
4. Rendez le paquet public. Par défaut, les nouveaux paquets sont privés et ne sont visibles que par vous. Accédez à `https://github.com/<nom_utilisateur>?tab=packages`, ouvrez le paquet concerné, puis allez dans **Package settings > Danger Zone > Change visibility > Public**.

---