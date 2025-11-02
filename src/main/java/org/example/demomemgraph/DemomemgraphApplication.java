package org.example.demomemgraph;

import org.neo4j.driver.Driver;
import org.neo4j.driver.GraphDatabase;
import org.neo4j.driver.Result;
import org.neo4j.driver.Session;
import org.neo4j.driver.Record;
import org.neo4j.driver.Values;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.CrossOrigin;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@SpringBootApplication
@RestController
@CrossOrigin(origins = "http://localhost:8080") // Permite cereri de la frontend
public class DemomemgraphApplication {

    private Driver driver; // Driver-ul pentru conexiunea la Memgraph

    // Metodă care se execută la pornirea aplicației
    @PostConstruct
    public void initializeDriver() {
        try {
            this.driver = GraphDatabase.driver("bolt://localhost:7687");
            System.out.println("Conectat cu succes la Memgraph (Spring Boot)!");
        } catch (Exception e) {
            System.err.println("Eroare la conectarea cu Memgraph: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // Metodă care se execută la oprirea aplicației
    @PreDestroy
    public void closeDriver() {
        if (this.driver != null) {
            System.out.println("Se închide conexiunea la Memgraph...");
            this.driver.close();
        }
    }

    /**
     * Endpoint API pentru a căuta detaliile unei singure cărți după titlu.
     */
    @GetMapping("/api/carte/{titlu}")
    public ResponseEntity<Map<String, Object>> getDetaliiCarte(@PathVariable String titlu) {
        // Folosim try-with-resources pentru a închide sesiunea automat
        try (Session session = driver.session()) {

            // Interogarea Cypher complexă
            // Folosește OPTIONAL MATCH pentru a returna null dacă o relație nu există
            String query = """
                MATCH (b:Book {title: $titlu})
                OPTIONAL MATCH (a:Author)-[:WROTE]->(b)
                OPTIONAL MATCH (p:Publisher)-[:PUBLISHED]->(b)
                OPTIONAL MATCH (b)-[:BELONGS_TO]->(g:Genre)
                RETURN
                    b.title AS titlu,
                    a.name AS autor,
                    p.name AS editura,
                    b.year AS an,
                    b.pages AS pagini,
                    collect(g.name) AS genuri
                LIMIT 1
            """;

            Result result = session.run(query, Values.parameters("titlu", titlu));

            if (result.hasNext()) {
                Record record = result.single();
                Map<String, Object> detalii = new HashMap<>();

                // Adăugăm proprietățile simple
                detalii.put("titlu", record.get("titlu").asString(null));
                detalii.put("autor", record.get("autor").asString(null));
                detalii.put("editura", record.get("editura").asString(null));
                detalii.put("an", record.get("an").asObject()); // Poate fi null
                detalii.put("pagini", record.get("pagini").asObject()); // Poate fi null

                // Procesăm lista de genuri
                List<String> genuri = record.get("genuri").asList(Object::toString);
                // Filtrăm valorile null dacă un gen nu are nume (deși nu ar trebui)
                // și unim string-urile
                String genuriString = genuri.stream()
                        .filter(g -> g != null && !g.equals("null"))
                        .collect(Collectors.joining(", "));

                detalii.put("genuri", genuriString.isEmpty() ? null : genuriString);

                return ResponseEntity.ok(detalii);
            } else {
                // Nu am găsit cartea, returnăm 404 Not Found
                return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
            }

        } catch (Exception e) {
            System.err.println("Eroare la interogarea cărții: " + e.getMessage());
            e.printStackTrace();
            // Eroare internă de server
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    // --- ENDPOINT NOU ---
    /**
     * Endpoint API pentru a returna o listă cu toate titlurile de cărți.
     */
    @GetMapping("/api/carti")
    public ResponseEntity<List<String>> getToateCartile() {
        try (Session session = driver.session()) {
            String query = "MATCH (b:Book) RETURN b.title AS titlu ORDER BY titlu";

            Result result = session.run(query);

            // Colectăm toate titlurile într-o listă de String-uri
            List<String> titluri = result.stream()
                    .map(record -> record.get("titlu").asString())
                    .collect(Collectors.toList());

            return ResponseEntity.ok(titluri);

        } catch (Exception e) {
            System.err.println("Eroare la preluarea listei de cărți: " + e.getMessage());
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }


    // Metoda main care pornește serverul
    public static void main(String[] args) {
        SpringApplication.run(DemomemgraphApplication.class, args);
    }
}
