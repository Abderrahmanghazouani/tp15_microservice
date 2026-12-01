# TP 15 : Service GraphQL avec Spring Boot (banque-service)

Module **Architecture Microservices : conception, déploiement et orchestration**.

## 1. Objectif

Créer une API **GraphQL** avec **Spring for GraphQL** pour gérer des **comptes bancaires** :

- lister les comptes ;
- chercher un compte par son id ;
- créer un compte ;
- calculer des statistiques sur les soldes.

Les données sont stockées dans une base **H2** en mémoire avec Spring Data JPA, et les tests se font dans **GraphiQL**.

| Élément | Valeur |
|---|---|
| Port | **8082** |
| Endpoint GraphQL | `POST http://localhost:8082/graphql` |
| Interface de test | http://localhost:8082/graphiql |
| Console H2 | http://localhost:8082/h2-console (`jdbc:h2:mem:banque`, `sa`, pas de mot de passe) |
| Stack | Java 17, Spring Boot 3.5.6, Spring for GraphQL, Spring Web, Spring Data JPA, H2, Lombok |

## 2. Structure du projet

```
tp15/
├── pom.xml
└── src/main/
    ├── java/org/example/banqueservice/
    │   ├── Tp15Application.java
    │   ├── entities/        Compte.java, TypeCompte.java
    │   ├── repositories/    CompteRepository.java
    │   ├── controllers/     CompteControllerGraphQL.java
    │   └── exception/       GraphQLExceptionHandler.java
    └── resources/
        ├── application.properties
        └── graphql/schema.graphqls
```

![Structure et démarrage](screenshots/01-intellij-structure-demarrage.jpg)

L'application démarre avec les messages `Tomcat started on port 8082` et `Started Tp15Application`. On voit aussi la ligne `H2 console available at '/h2-console'`.

## 3. Étapes réalisées

### Étape 1 : création du projet

Projet généré sur Spring Initializr (Maven, Java 17) avec les dépendances : Spring for GraphQL, Spring Web, Spring Data JPA, H2 Database et Lombok.

### Étape 2 : `application.properties`

```properties
spring.datasource.url=jdbc:h2:mem:banque
spring.datasource.driverClassName=org.h2.Driver
spring.datasource.username=sa
spring.datasource.password=
spring.jpa.database-platform=org.hibernate.dialect.H2Dialect
spring.h2.console.enabled=true
spring.h2.console.path=/h2-console
server.port=8082
spring.jpa.hibernate.ddl-auto=update
spring.graphql.graphiql.enabled=true
```

### Étape 3 : entités et repository

```java
@Entity @Data @NoArgsConstructor @AllArgsConstructor
public class Compte {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private double solde;
    @Temporal(TemporalType.DATE)
    private Date dateCreation;
    @Enumerated(EnumType.STRING)
    private TypeCompte type;
}

public enum TypeCompte { COURANT, EPARGNE }
```

L'énoncé utilise `compteRepository.sumSoldes()` sans fournir le repository. Je l'ai donc écrit :

```java
public interface CompteRepository extends JpaRepository<Compte, Long> {
    @Query("select coalesce(sum(c.solde), 0) from Compte c")   // 0 au lieu de null si aucun compte
    double sumSoldes();
}
```

### Étape 4 : le schéma GraphQL (`resources/graphql/schema.graphqls`)

```graphql
enum TypeCompte { COURANT EPARGNE }

type Query {
    allComptes: [Compte]
    compteById(id : ID): Compte
    totalSolde: SoldeStats
}

type Compte {
    id: ID
    solde: Float
    dateCreation: String
    type: TypeCompte
}

type Mutation {
    saveCompte(compte: CompteRequest): Compte
}

input CompteRequest {
    solde: Float
    dateCreation: String
    type: TypeCompte
}

type SoldeStats {
    count: Int
    sum: Float
    average: Float
}
```

### Étape 5 : le contrôleur GraphQL

```java
@Controller
@AllArgsConstructor
public class CompteControllerGraphQL {
    private CompteRepository compteRepository;

    @QueryMapping
    public List<Compte> allComptes() { return compteRepository.findAll(); }

    @QueryMapping
    public Compte compteById(@Argument Long id) {
        Compte compte = compteRepository.findById(id).orElse(null);
        if (compte == null) throw new RuntimeException(String.format("Compte %s not found", id));
        return compte;
    }

    @MutationMapping
    public Compte saveCompte(@Argument Compte compte) { return compteRepository.save(compte); }

    @QueryMapping
    public Map<String, Object> totalSolde() {
        long count = compteRepository.count();
        double sum = compteRepository.sumSoldes();
        double average = count > 0 ? sum / count : 0;
        return Map.of("count", count, "sum", sum, "average", average);
    }
}
```

Chaque méthode annotée `@QueryMapping` ou `@MutationMapping` est reliée au champ du schéma **qui porte le même nom**. `@Argument` récupère l'argument GraphQL de même nom.

### Étape 6 : gestion des exceptions

```java
@Component
public class GraphQLExceptionHandler extends DataFetcherExceptionResolverAdapter {
    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        return new GraphQLError() {
            @Override public String getMessage() { return ex.getMessage(); }
            @Override public List<SourceLocation> getLocations() { return null; }
            @Override public ErrorClassification getErrorType() { return null; }
        };
    }
}
```

Sans ce gestionnaire, le client ne recevrait qu'un message générique `INTERNAL_ERROR`. Avec lui, il reçoit le vrai message de l'exception.

## 4. Tests avec GraphiQL (étape 7)

### Mutation `saveCompte` : création d'un compte COURANT

```graphql
mutation {
  saveCompte(compte: {solde: 1500.0, dateCreation: "2024/11/18", type: COURANT}) {
    id solde dateCreation type
  }
}
```

![saveCompte COURANT](screenshots/03-mutation-saveCompte-courant.jpg)

### Mutation `saveCompte` : création d'un compte EPARGNE

![saveCompte EPARGNE](screenshots/04-mutation-saveCompte-epargne.jpg)

> **Remarque sur la date** : le champ `dateCreation` est une `java.util.Date`. On l'envoie au format **`"2024/11/18"`**, que Spring sait convertir en `Date`. Dans la réponse de la mutation, la date apparaît sous la forme renvoyée par `Date.toString()` (`Mon Nov 18 00:00:00 UTC 2024`). Après relecture depuis la base, Hibernate renvoie une `java.sql.Date`, affichée au format `2024-11-18`.

### Query `allComptes`

```graphql
query { allComptes { id solde dateCreation type } }
```

![allComptes](screenshots/05-query-allComptes.jpg)

### Query `compteById`

```graphql
query { compteById(id: 4) { id solde dateCreation type } }
```

![compteById](screenshots/06-query-compteById.jpg)

### Query `totalSolde` (statistiques)

```graphql
query { totalSolde { count sum average } }
```

Résultat : `count = 4`, `sum = 7500`, `average = 1875`, c'est-à-dire (1500 × 3 + 3000) / 4.

![totalSolde](screenshots/07-query-totalSolde.jpg)

### Gestion d'erreur : compte inexistant

```graphql
query { compteById(id: 99) { id solde type } }
```

Réponse : `"errors": [{ "message": "Compte 99 not found" }]` et `"data": { "compteById": null }`. Le message personnalisé est bien transmis par `GraphQLExceptionHandler`.

![Erreur compte 99](screenshots/08-erreur-compteById-99.jpg)

### Vérification dans la base H2

```sql
SELECT * FROM COMPTE;
```

![Console H2](screenshots/02-h2-console-table-compte.jpg)

La table `COMPTE`, créée par Hibernate grâce à `ddl-auto=update`, contient bien les 4 comptes enregistrés par les mutations.

## 5. Problèmes rencontrés et solutions

| Problème | Cause | Solution |
|---|---|---|
| `java: error: release version 5 not supported` | IntelliJ n'arrivait pas à charger le projet Maven : Spring Boot 4.2.0 n'était pas disponible localement, et Maven 3.10.2 était imposé par le wrapper (erreur `Guice injector`). Le module compilait alors en Java 5 par défaut. | `pom.xml` passé sur **Spring Boot 3.5.6** (la version 3.5 demandée par l'énoncé), wrapper sur **Maven 3.9.9**, puis *Reload Maven project* |
| `ClassNotFoundException: TypeCompte` au démarrage | DevTools a redémarré l'application pendant que la classe était encore en cours de compilation | Arrêter l'application, *Build → Rebuild Project*, puis relancer |
| `CompteRepository` / `sumSoldes()` absents de l'énoncé | — | Repository écrit avec une requête JPQL `coalesce(sum(c.solde), 0)` |
| Date au format `"2024-11-18"` | Conversion `String` → `java.util.Date` | Utiliser `"2024/11/18"` |

## 6. Lancer le projet

```bash
git clone https://github.com/Abderrahmanghazouani/tp15_microservice.git
cd tp15_microservice
./mvnw spring-boot:run          # ou ▶ sur Tp15Application dans IntelliJ
# puis ouvrir http://localhost:8082/graphiql
```

## 7. Résumé de révision pour le QCM

- **GraphQL vs REST** :
  - GraphQL a **un seul endpoint** (`/graphql`, en POST), alors que REST a une URL par ressource.
  - Avec GraphQL, le **client choisit les champs** qu'il reçoit. Il n'y a donc ni *over-fetching* (recevoir des champs inutiles) ni *under-fetching* (devoir faire plusieurs appels).
  - L'API est décrite par un **schéma fortement typé**.
- **Le schéma (SDL)**, placé dans `resources/graphql/*.graphqls` :
  - `type` décrit un objet, `enum` une énumération et `input` un objet passé en argument ;
  - `Query` sert à **lire**, `Mutation` à **écrire** (et `Subscription` au temps réel) ;
  - les scalaires sont `ID`, `String`, `Int`, `Float` et `Boolean`, et `[Type]` désigne une liste ;
  - `!` signifie « obligatoire » (non null).
- **Spring for GraphQL** :
  - les annotations sont `@Controller`, `@QueryMapping`, `@MutationMapping`, `@Argument` et `@SchemaMapping` ;
  - **le nom de la méthode doit être celui du champ du schéma** ;
  - `@Argument("x")` permet de lier un argument dont le nom est différent de celui du paramètre.
- **Les erreurs** :
  - on les gère en étendant `DataFetcherExceptionResolverAdapter` et en redéfinissant `resolveToSingleError` ;
  - la réponse HTTP reste **200**, les erreurs sont dans le tableau `errors[]` et la donnée concernée vaut `null`.
- **GraphiQL** est l'interface web de test (`/graphiql`), activée avec `spring.graphql.graphiql.enabled=true`.
- **H2** est une base en mémoire (`jdbc:h2:mem:banque`), vidée à chaque redémarrage. Sa console est sur `/h2-console`, et `ddl-auto=update` crée les tables automatiquement.
- **JPA** :
  - `@Entity` et `@Id` + `@GeneratedValue(IDENTITY)` définissent la table et sa clé ;
  - `@Enumerated(EnumType.STRING)` enregistre le **nom** de l'enum plutôt que sa position ;
  - `@Temporal(TemporalType.DATE)` sert aux dates ;
  - `JpaRepository` fournit `findAll`, `findById`, `save` et `count` ;
  - `@Query` permet d'écrire des agrégats en JPQL.
- **Lombok** : `@Data` génère les getters, setters, `toString`, `equals` et `hashCode`. `@AllArgsConstructor` génère un constructeur avec tous les champs, ce qui sert à injecter le repository par le constructeur.
