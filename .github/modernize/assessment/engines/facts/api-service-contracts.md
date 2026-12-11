# API & Service Communication Contracts

La surface publique comprend des routes REST, GraphQL, SOAP, gRPC, WebSocket et JWT via Spring Cloud Gateway. Les échanges principaux sont synchrones entre l'orchestrateur et les services métier, tandis que RabbitMQ transporte les événements métier de manière asynchrone avec un secours HTTP.

## Service Catalog

| Service | Port | Category | Purpose |
|---|---:|---|---|
| web-client | 3000 | API Layer | PWA React/Vite servie par Spring Boot; interface utilisateur et configuration JavaScript |
| api-gateway | 8080 (Docker configurable) | API Layer | Point d'entrée Spring Cloud Gateway, authentification JWT et contrôle d'accès |
| soap-service | 8081 | Business | Service CNAM JAX-WS simulé pour droits, historique, feuilles de soins et garanties |
| rest-service | 8082 | Business | Portail patient, rendez-vous, documents, PDF/QR, urgences et statistiques |
| graphql-service | 8083 | Business | Tableau médical GraphQL, dossier patient, fiches d'intervention et abonnements WebSocket |
| grpc-service | 9090 | Business | Télémétrie IoT médicale, alertes critiques et simulations gRPC |
| orchestrator | 8084 | Business | Workflow d'urgence et pont REST/GraphQL/SOAP/gRPC/FHIR |
| notification-service | 8085 | Business | Notifications SMS/e-mail, historique et signalisation WebRTC |
| grpc-contract | bibliothèque Maven | Infrastructure | Contrats protobuf partagés générés pour les clients et serveurs gRPC |
| rabbitmq | 5672, 15672 | Infrastructure | Exchange topic `health.events` et console d'administration |

Les ports SOAP, REST, GraphQL, gRPC, orchestrateur et notification proviennent des configurations ou des variables Docker. Le service gRPC utilise HTTP/2 sur 9090 et ne dispose pas de TLS.

## API Endpoints Inventory

Les chemins ci-dessous sont les chemins internes des services. Les chemins publics passent généralement par la Gateway avec les préfixes décrits dans les routes.

| Service | Method | Path | Request Type | Response Type |
|---|---|---|---|---|
| api-gateway | POST | `/api/auth/login` | Map `username`, `password` | Map `token`, `role`, `patientId`, `nom`, `username`; 401 |
| REST `/medecins` | GET | `/api/medecins` | aucun | `Medecin[]` |
| REST créneaux | GET/POST/DELETE | `/api/slots`, `/api/slots/{id}` | GET: query `speciality`, `medecin`; POST: `SlotRequest`; DELETE: `id` | `Slot[]`, `Slot`, Map supprimé; 400/404/409/403 |
| REST rendez-vous | GET/POST/PUT/DELETE | `/api/appointments`, `/api/appointments/all`, `/api/appointments/agenda`, `/api/appointments/{id}` | query `patientId`/`medecin`; `BookRequest`; `MoveRequest` | `Appointment[]`, `Appointment`, Map supprimé |
| REST dossiers | GET/PUT | `/api/patients`, `/api/patients/{id}` | path `id`; PUT: `Patient` | `Patient[]`, `Patient`; 400/404 |
| REST prescriptions/chirurgies | GET/POST | `/api/prescriptions`, `/api/chirurgies` | query `patientId`; POST: `ChirurgieRequest` | `Prescription[]`, `Chirurgie[]`, `Chirurgie`; 404 |
| REST rappels/stats/ambulances | GET | `/api/rappels`, `/api/stats`, `/api/ambulances` | query `patientId` | Map/listes de rappels, statistiques ou `Ambulance[]` |
| REST urgences | POST/GET | `/api/urgences`, `/api/urgences/{id}` | `UrgenceRequest`; path `id` | vue d'urgence en Map; 404/403 |
| REST documents | GET/POST | `/api/documents`, `/api/documents/{code}/pdf`, `/api/ordonnances`, `/api/certificats`, `/api/documents/feuille` | query `patientId`; `OrdonnanceRequest`; `CertificatRequest`; Map feuille | `DocMeta[]`, PDF, `DocMeta` ou PDF |
| REST vérification | GET | `/api/verify/{code}` | path `code` | HTML authentique ou 404 |
| GraphQL | POST | `/graphql` via `/api/graphql` | document GraphQL + variables | réponse JSON GraphQL |
| GraphQL WebSocket | Subscription | `/graphql` via `/api/graphql-ws` | WebSocket subscription | flux `FicheIntervention` |
| gRPC | streaming/unary | `telemetrie.TelemetrieService` | `Mesure`, `Abonnement`, `CapteurRequest` | `Resume`, stream `Alerte`, `EtatCapteur` |
| SOAP | POST SOAP/HTTP | `/soap/cnam?wsdl` | actions JAX-WS | `Droits`, `FeuilleDeSoins`, historique, `Comparaison` |
| Orchestrateur gRPC | GET/POST | `/api/orchestrateur/capteur/{patientId}`, `/simuler-crise/{patientId}`, `/simuler-degradation/{patientId}` | path `patientId` | Map état, Map statut |
| Orchestrateur workflow | POST/GET | `/api/orchestrateur/urgence`, `/api/orchestrateur/alertes`, `/api/orchestrateur/interventions` | `Urgence` JSON; alerte interne; aucun | `Intervention[]` ou `Intervention`; 400 |
| Orchestrateur SOAP | GET/POST | `/api/orchestrateur/droits`, `/historique`, `/comparer`, `/feuille-de-soins`, `/feuille-pdf` | query ou Map feuille | droits, historique, comparaison, feuille ou PDF |
| Orchestrateur santé/FHIR | GET | `/api/orchestrateur/ma-sante`, `/api/orchestrateur/fhir/Observation` | query `jours`, `patientId`/`patient` | dossier patient ou Bundle FHIR `Observation`; 400/403/404 |
| Orchestrateur administration | GET | `/api/orchestrateur/services`, `/api/orchestrateur/stats` | aucun | états REST/SOAP/GraphQL/gRPC; statistiques agrégées |
| Assistant | POST | `/api/assistant/chat`, `/api/assistant/confirm` | JSON de chat/confirmation | Map ou réponse textuelle JSON |
| Notifications | GET/PUT/POST | `/api/notifications`, `/non-lues`, `/{id}/lue`, `/lues`, `/config`, `/test`, `/events` | filtres; Map test/événement | `Notification[]`, compte, Notification, configuration ou statut accepté |
| Téléconsultation | WebSocket | `/api/ws-visio` via `/ws/visio` | messages WebRTC textuels | relay des messages entre membres d'une salle |
| Web client | GET | `/config.js` | aucun | JavaScript runtime contenant `GATEWAY_URL` |

### Opérations SOAP CNAM

Le contrat expose `verifierDroitsCNAM(idPatient, codeActe)`, `emettreFeuilleDeSoins(idPatient, codeActe, montant)`, `consulterHistorique(idPatient)` et `comparerGaranties(idPatient, acteA, acteB)`.

### GraphQL

Queries: `patients(service, pathologie, risque)`, `patient(id)`, `fichesIntervention`.

Mutation: `creerFiche(input: FicheInput!)`, `mettreAJourStatut(id, statut)`.

Subscriptions: `nouvelleFiche`, `ficheMiseAJour`.

## Management & Observability Endpoints

| Service | Endpoint | Custom Metrics |
|---|---|---|
| REST | `/v3/api-docs`, `/swagger-ui.html` | Aucun metric Micrometer identifié |
| Orchestrateur | `/api/orchestrateur/services`, `/api/orchestrateur/stats` | Ping logique SOAP/REST/GraphQL/gRPC |
| REST | `/api/stats` | Compteurs en mémoire: rendez-vous, créneaux libres, urgences, patients |
| GraphQL | `/graphiql` | Aucun |
| RabbitMQ | `:15672` | Console du broker |
| Tous les Spring services | Aucun endpoint Actuator configuré | Aucun Prometheus/Micrometer identifié |

## DTOs & Contracts

Le contrat REST utilise des records Java 17 immuables dans `Models`, pour les créneaux, rendez-vous, patients, médecins, prescriptions, ordonnances, certificats, chirurgies, documents, ambulances et urgences. Les corps `SlotRequest`, `BookRequest`, `MoveRequest`, `OrdonnanceRequest`, `CertificatRequest`, `ChirurgieRequest` et `UrgenceRequest` sont des types de requête; les records d'entité sont des réponses. `DocMeta` est un métacontrat métier pour l'authenticité des PDF.

GraphQL définit des records immuables correspondant au SDL pour les patients, constantes, alertes, soins, scores, facteurs et fiches. `FicheInput` est le seul payload d'entrée GraphQL documenté.

SOAP échange des POJO JAX-WS `Droits`, `FeuilleDeSoins` et `Comparaison`, exposés automatiquement comme types XSD dans le WSDL.

gRPC est contracté par `telemetrie.proto`: `Mesure`, `Resume`, `Abonnement`, `Alerte`, `CapteurRequest` et `EtatCapteur`.

Les endpoints REST utilisent JSON via Jackson. Les PDF sont binaires `application/pdf`; la vérification est du HTML. GraphQL sérialise les résultats JSON et les souscriptions sont WebSocket.

## Communication Patterns

- Les clients passent par Spring Cloud Gateway, qui réécrit les préfixes REST vers les backends et route GraphQL, notifications, WebSocket et orchestrateur.
- Les communications synchrones principales utilisent `RestClient`/`HttpClient`: orchestrateur vers REST, GraphQL et notification; notification vers REST; orchestrateur vers SOAP. Les appels gRPC sont bloquants avec échéance de 3 secondes pour les opérations métier et 2 secondes pour le ping administrateur.
- SOAP est appelé par l'orchestrateur pour les droits CNAM, l'émission des feuilles de soins et l'historique.
- RabbitMQ utilise l'exchange durable `health.events` en routage topic. Les clés connues couvrent les rendez-vous, documents, chirurgies, alertes, interventions et changements d'intervention.
- En cas d'indisponibilité de RabbitMQ, REST, gRPC et orchestrateur basculent sur HTTP vers `/api/notifications/events`; les alertes critiques du gRPC sont aussi envoyées à `/api/orchestrateur/alertes`. Ces secours HTTP sont des tentatives simples sans file locale ni circuit breaker Resilience4j/Polly.
- Les publications REST/orchestrateur sont asynchrones dans `CompletableFuture`. gRPC publie dans un executor dédié. Aucun mécanisme de retry configurable ni circuit breaker n'est identifiable.
- Aucune découverte dynamique n'est utilisée: les adresses sont définies par DNS Docker ou URL hardcodée dans les propriétés. Le RabbitMQ écoute sur `5672`; sa console est sur `15672`.
- La séquence d'urgence vérifie SOAP, récupère le patient REST, crée l'urgence REST, muté une fiche GraphQL, programme les statuts et facture ensuite par SOAP.
- JWT est obligatoire sur toutes les routes sauf les prérequis CORS, `/api/auth/**` et `/api/verify/**`. Le filtre transmet `X-User`, `X-Role`, `X-Patient-Id` et `X-Nom`. Les rôles sont `patient`, `doctor`, `admin`; les patients sont limités à leurs propres identifiants, tandis que certaines routes sont réservées aux médecins ou administrateurs.
- `/api/notifications/events` et `/api/orchestrateur/alertes` sont interdites via la Gateway. Le REST direct reste exposé sur son port Docker et peut contourner certaines restrictions de la Gateway.
- Aucun TLS/HTTPS n'est configuré dans les configurations locales. gRPC est en clair. Les mots de passe de démonstration sont simulés et le secret JWT utilise une valeur par défaut non sécurisée à remplacer.

## Service Technology Matrix

| Service | Web | Data Access | Discovery | Gateway | Actuator | Cache | Metrics |
|---|---|---|---|---|---|---|---|
| web-client | Spring MVC + React/Vite | mémoire côté serveur minimale | aucun | aucun | non | aucun | aucun |
| api-gateway | Spring Cloud Gateway WebFlux | aucun | URLs configurées | oui | non | aucun | aucun |
| soap-service | JAX-WS stand-alone | Maps en mémoire | aucun | non | non | aucun | aucun |
| rest-service | Spring MVC | Maps/Listes en mémoire | URL notif | non | non | aucun | compteurs ad hoc |
| graphql-service | Spring for GraphQL | Maps/Listes en mémoire | URLs via appels | non | non | aucun | aucun |
| grpc-service | gRPC Netty | état en mémoire | URLs/RabbitMQ | non | non | aucun | aucun |
| orchestrator | Spring MVC | listes en mémoire | URLs configurées | route assistante | non | aucun | ping ad hoc |
| notification-service | Spring MVC + WebSocket | store mémoire | URL REST/RabbitMQ | non | non | anti-spam en mémoire | aucun |
| rabbitmq | AMQP broker | exchange durable | DNS Docker | non | console | aucun | console |

## Service Communication Sequence

<!-- mermaid-checked: every participant uses `participant Id as "Label"`, no \n in aliases/messages/notes, every alt/opt/loop closed by end, no `:` inside any alias -->
```mermaid
sequenceDiagram
    participant Client as "Client"
    participant Gateway as "API Gateway"
    participant Grpc as "gRPC Telemetrie"
    participant Orch as "Orchestrateur"
    participant Soap as "SOAP CNAM"
    participant Rest as "REST Service"
    participant Graph as "GraphQL Service"
    participant Broker as "RabbitMQ"
    participant Notify as "Notifications"

    Client->>Gateway: Login username password
    Gateway-->>Client: JWT
    Grpc-)Broker: alert.critical
    alt RabbitMQ Available
        Broker-)Notify: alert.critical
        Broker-)Orch: alert.critical
    else RabbitMQ Fallback
        Grpc->>Notify: POST notification event
        Grpc->>Orch: POST orchestrateur alertes
    end
    Orch->>Soap: verifierDroitsCNAM
    Soap-->>Orch: Droits CNAM
    Orch->>Rest: GET patient profile
    Rest-->>Orch: Patient
    Orch->>Rest: POST urgence
    Rest-->>Orch: Ambulance and ETA
    Orch->>Graph: mutation creerFiche
    Graph-->>Orch: FicheIntervention
    Graph--)Client: nouvelleFiche subscription
    Orch->>Rest: follow intervention status
    Rest-->>Orch: urgency status
    Orch-)Broker: intervention.created
    alt RabbitMQ Available
        Broker-)Notify: intervention event
    else RabbitMQ Fallback
        Orch->>Notify: POST notification event
    end
    Notify-->>Notify: SMS email notification
    Orch->>Soap: emettreFeuilleDeSoins
    Soap-->>Orch: FeuilleDeSoins
    Orch->>Graph: mutation mettreAJourStatut TERMINEE
    Graph--)Client: ficheMiseAJour subscription
```
