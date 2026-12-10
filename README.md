# Smart Healthcare : plateforme de services interopérables (SOC 2026-2027)

## Architecture
```
Navigateur (PWA) ─► web-client :3000 ─► API Gateway :8080 (JWT, rôles, WebSocket)
                                          ├─ /api/rest/**            ─► rest-service         :8082  REST + OpenAPI, PDF + QR code
                                          ├─ /api/graphql (+ -ws)    ─► graphql-service      :8083  GraphQL (query, mutation, SUBSCRIPTION)
                                          ├─ /api/notifications/**   ─► notification-service :8085  SMS / e-mail simulés  (5e service)
                                          ├─ /api/ws-visio           ─► notification-service        signalisation WebRTC (téléconsultation)
                                          ├─ /api/verify/**          ─► rest-service                vérification publique des PDF (QR code)
                                          └─ /api/orchestrateur/**, /api/assistant/**
                                                                    ─► orchestrator         :8084
                                                                        ├─ SOAP ─► soap-service :8081 (WSDL, JAX-WS)
                                                                        ├─ gRPC ─► grpc-service :9090 (.proto) + capteurs IoT virtuels
                                                                        └─ FHIR, PDF des feuilles de soins, assistant (outils)

                RabbitMQ :5672 (interface :15672)  échange "health.events" (topic)
   grpc-service ──publie──► alert.critical, alert.warning
   rest-service ──publie──► rdv.booked, document.sent, chirurgie.scheduled
   orchestrator ──publie──► intervention.created      ◄──s'abonne── alert.critical
   notification-service ◄──s'abonne── # (tous les événements)
```
Workflow d'urgence (orchestrator/WorkflowService) : alerte (RabbitMQ) -> SOAP (CNAM) -> REST (ambulance) -> GraphQL (fiche) -> abonnement GraphQL = fiche en direct chez le médecin.

## Fonctions ajoutées
| Fonction | Où |
|---|---|
| Notifications **réelles** : e-mail (SMTP Gmail) + SMS (Twilio ou SMS Gateway Android), historique lu / non lu dans le tableau de bord du patient, cloche avec compteur | notification-service, page Notifications |
| Broker RabbitMQ + **secours HTTP** si RabbitMQ est arrêté (les notifications passent quand même) | grpc-service, rest-service, orchestrator -> notification-service |
| Médecin : création / suppression de créneaux, rédaction (ordonnance multi-lignes, certificat, chirurgie), actes & facturation CNAM | page Agenda, Rédaction, Actes |
| Admin : état des services, canaux de notification + envoi de test, ressources (carte des ambulances, médecins, patients, RDV, urgences) | pages Services, Ressources |
| Abonnement GraphQL (WebSocket) : fiches d'intervention en direct | graphql-service, page Interventions |
| FHIR : constantes en ressources Observation (LOINC / UCUM) | orchestrator `/api/orchestrateur/fhir/Observation` |
| Score de risque explicable + détection de tendance anormale | graphql-service (score), grpc-service (tendance) |
| PDF (ordonnance, certificat, feuille de soins) + QR code de vérification | rest-service (OpenPDF, ZXing) |
| Ordonnance / certificat rédigés par le médecin et envoyés au patient | page « Ordonnances & certificats » |
| Rappels de chirurgie (J-7, J-3, J-1, jour J) | rest-service `/chirurgies`, page Rappels |
| Téléconsultation vidéo (WebRTC) + PWA installable | page Téléconsultation, manifest + service worker |
| Interface React refaite : 3 espaces (patient 12 pages, médecin 8, admin 5), clair / sombre, FR / EN / AR (RTL), accessible (clavier, ARIA, contrastes, cibles 44 px), responsive | web-client/frontend |
| 10 patients, 8 médecins | tous les services |
| Assistant : maladies, médicaments, score, chirurgies | orchestrator/assistant |

## Prérequis : Java 17, Maven 3.9+, Node 18+ (pour reconstruire l'interface), Docker

## Configurer les notifications réelles (SMS + e-mail)
Copier `.env.example` en `.env` (à la racine) et remplir :
* **E-mail** : `MAIL_USERNAME` = adresse Gmail d'envoi, `MAIL_PASSWORD` = *mot de passe d'application* Gmail (Compte Google -> Sécurité -> Validation en 2 étapes -> Mots de passe des applications). Destinataire : `NOTIF_EMAIL_TO` (défaut felhinagham885@gmail.com).
* **SMS** : `SMS_PROVIDER=smsgate` (appli Android « SMS Gateway for Android », mode Cloud : identifiants affichés dans l'appli -> `SMSGATE_USERNAME` / `SMSGATE_PASSWORD` ; le téléphone envoie de vrais SMS) **ou** `SMS_PROVIDER=twilio` (`TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN`, `TWILIO_FROM` ; en compte d'essai, vérifier d'abord le numéro +21626321268). Destinataire : `NOTIF_SMS_TO` (défaut +21626321268).
* Sans identifiants, les messages restent visibles dans le tableau de bord avec le statut « Simulé ». Tester : compte `admin` -> Services -> « Envoyer un test ». Anti-spam : un même message n'est renvoyé qu'après 60 s (`NOTIF_ANTISPAM`).
* Sans Docker (VS Code / terminal), définir les mêmes variables d'environnement avant `mvn -pl notification-service spring-boot:run`.

## Interface web (React + Vite)
Sources : `web-client/frontend/src`. La compilation écrit dans `web-client/src/main/resources/static` (déjà compilée dans l'archive) :

    cd web-client/frontend
    npm install
    npm run build        (ou npm run dev pour le rechargement à chaud sur http://localhost:5173)

Le Dockerfile du web-client compile l'interface automatiquement.

## Lancement avec Docker (recommandé)
    docker compose down
    docker compose build --no-cache
    docker compose up
Client : http://localhost:3000 - RabbitMQ : http://localhost:15672 (guest / guest)

Port 8080 déjà pris (ex. Oracle XE / TNSLSNR) : mettre `GATEWAY_PORT=8090` dans `.env`.

## Lancement sans Docker
    docker run -d --name rabbit -p 5672:5672 -p 15672:15672 rabbitmq:3.13-management
    mvn install -DskipTests
    mvn -pl soap-service spring-boot:run          (un terminal par service, dans cet ordre)
    mvn -pl rest-service spring-boot:run
    mvn -pl graphql-service spring-boot:run
    mvn -pl grpc-service spring-boot:run
    mvn -pl notification-service spring-boot:run
    mvn -pl orchestrator spring-boot:run
    mvn -pl api-gateway spring-boot:run
    mvn -pl web-client spring-boot:run
Sans RabbitMQ : les services publient leurs événements en HTTP directement au notification-service (secours automatique) ; les notifications fonctionnent donc aussi. `ALERT_TRANSPORT=grpc` pour l'orchestrateur active le flux d'alertes gRPC direct.

Port 8080 déjà pris : lancer la Gateway sur un autre port et l'indiquer au client et à l'orchestrateur :

    set SERVER_PORT=8090 & mvn -pl api-gateway spring-boot:run
    set GATEWAY_URL=http://localhost:8090/api & mvn -pl web-client spring-boot:run
    set GATEWAY_URL=http://localhost:8090 & mvn -pl orchestrator spring-boot:run

## Comptes de démonstration
| Identifiant | Mot de passe | Rôle |
|---|---|---|
| patient1 ... patient10 | patient | Patients P001 à P010 |
| dr.ben, dr.trabelsi, dr.gharbi, dr.mansour, dr.khelifi, dr.jlassi, dr.hamdi, dr.sassi | doctor | 8 médecins (cardiologie, dermatologie, généraliste, pneumologie, endocrinologie, neurologie, ophtalmologie, chirurgie) |
| admin | admin | Administrateur |

## Scénarios de démo
1. **Alerte en direct** : fenêtre A `patient1` (Accueil), fenêtre B `dr.ben` (Interventions : badge « En direct »), fenêtre C `admin`. En C : « Simuler une crise ». En B la fiche apparaît sans rechargement ; en A l'ambulance roule ; page Notifications = SMS / e-mails.
2. **Anomalie avant le seuil critique** : « Simuler une dégradation progressive ». Après ~10 s un avertissement de tendance apparaît (page Accueil et Notifications), puis la crise critique vers 26 s.
3. **Ordonnance PDF** : `dr.ben` -> Ordonnances & certificats -> envoyer ; `patient1` -> Mes documents -> PDF ; scanner le QR code (page de vérification). Pour un scan depuis un téléphone : `PUBLIC_URL=http://<IP-du-PC>:8080`.
4. **Créneaux partagés** : `patient1` et `patient2` ouvrent Rendez-vous ; quand l'un réserve, le créneau disparaît chez l'autre en moins de 4 s ; le rendez-vous apparaît dans l'agenda du médecin.
5. **Téléconsultation** : `patient1` réserve un rendez-vous, puis bouton « Téléconsultation » ; le médecin l'ouvre depuis son Agenda (autoriser la caméra).
6. **Assistant** : « Dr Ghorbel est libre demain à 10h ? », « C'est quoi l'hypertension ? », « À quoi sert la metformine ? », « Pourquoi mon score de risque est-il élevé ? », « Quand est ma chirurgie ? ».

## Assistant
Sans clé : moteur de règles + base de connaissances (10 maladies, 12 médicaments, 3 langues). Avec un vrai LLM : `ANTHROPIC_API_KEY` (réponses libres). Informations générales uniquement : pas de diagnostic.

## Nouveaux points d'accès (via la Gateway, préfixe /api)
| Méthode | Chemin | Rôle |
|---|---|---|
| GET | /notifications?max=N, /notifications/non-lues | patient (les siennes), médecin, admin |
| PUT | /notifications/{id}/lue, /notifications/lues | idem |
| GET / POST | /notifications/config, /notifications/test | admin |
| POST / DELETE | /rest/slots, /rest/slots/{id} | médecin (ses créneaux), admin |
| GET | /rest/patients | médecin, admin |
| PUT | /rest/patients/{id} (profil : e-mail, téléphone, adresse validés) | patient (lui-même) |
| interne | /notifications/events, /orchestrateur/alertes (secours HTTP, bloqués par la Gateway) | services |

## Documentation technique
Plateforme démarrée : `sh docs/export-docs.sh` -> cnam.wsdl, openapi.json, schema.graphqls, telemetrie.proto.
Swagger UI : http://localhost:8082/swagger-ui.html - GraphiQL : http://localhost:8083/graphiql

## Données CNAM : simulation
Les tarifs (consultation généraliste 30 DT, spécialiste 45 DT) s'inspirent des tarifs conventionnels CNAM ; les taux (80 % / 50 %) suivent le cahier des charges. Les 3 filières de la CNAM réelle ne sont pas simulées.

## Limites connues
Données en mémoire (pas de base), mots de passe en clair dans la Gateway, gRPC sans TLS, visio en pair-à-pair (STUN public, pas de serveur TURN), le service REST n'est pas protégé contre un appel direct qui contournerait la Gateway.
