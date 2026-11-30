package in.fresherpilot.profile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Canonical tech skill names + aliases. Used to (1) normalise skills from any source so "springboot", "Spring-Boot"
 * and "spring boot" are one skill for the skill-gap engine, and (2) as the no-LLM fallback extractor.
 * Ambiguous English words ("go", "spring", "rest") are only matched in unambiguous forms.
 */
public final class SkillCatalog {

	/** lowercased canonical name or alias → canonical name (for normalising). */
	private static final Map<String, String> ALIASES = new LinkedHashMap<>();

	/** explicit aliases only → canonical name (for finding skills in free text). */
	private static final Map<String, String> SEARCH_ALIASES = new LinkedHashMap<>();

	private static final List<Map.Entry<Pattern, String>> PATTERNS = new ArrayList<>();

	static {
		add("Java", "java", "core java", "java 8", "java 11", "java 17", "java 21");
		add("Python", "python", "python3");
		add("JavaScript", "javascript", "js", "es6");
		add("TypeScript", "typescript", "ts");
		add("C", "c programming", "c language");
		add("C++", "c++", "cpp");
		add("C#", "c#", "csharp");
		add("Go", "golang");
		add("Kotlin", "kotlin");
		add("Rust", "rust");
		add("PHP", "php");
		add("Ruby", "ruby");
		add("Swift", "swift");
		add("Dart", "dart");
		add("R", "r programming", "r language");
		add("SQL", "sql");
		add("HTML", "html", "html5");
		add("CSS", "css", "css3");
		add("Spring Boot", "spring boot", "springboot", "spring-boot");
		add("Spring Framework", "spring framework", "spring mvc", "spring core");
		add("Spring Security", "spring security");
		add("Spring Data JPA", "spring data jpa", "spring data");
		add("Spring AI", "spring ai");
		add("Microservices", "microservices", "microservice", "micro services");
		add("Hibernate", "hibernate");
		add("JPA", "jpa");
		add("JDBC", "jdbc");
		add("Maven", "maven");
		add("Gradle", "gradle");
		add("JUnit", "junit", "junit5", "junit 5");
		add("Mockito", "mockito");
		add("REST APIs", "rest api", "rest apis", "restful", "restful api", "restful apis", "rest services");
		add("GraphQL", "graphql");
		add("gRPC", "grpc");
		add("Node.js", "node.js", "nodejs", "node js");
		add("Express.js", "express.js", "expressjs");
		add("React", "react", "react.js", "reactjs");
		add("Next.js", "next.js", "nextjs");
		add("Angular", "angular", "angularjs");
		add("Vue.js", "vue", "vue.js", "vuejs");
		add("Redux", "redux");
		add("Tailwind CSS", "tailwind", "tailwindcss", "tailwind css");
		add("Bootstrap", "bootstrap");
		add("Django", "django");
		add("Flask", "flask");
		add("FastAPI", "fastapi");
		add(".NET", ".net", "dotnet", "asp.net");
		add("Flutter", "flutter");
		add("React Native", "react native");
		add("Android", "android");
		add("MySQL", "mysql");
		add("PostgreSQL", "postgresql", "postgres");
		add("MongoDB", "mongodb", "mongo");
		add("Redis", "redis");
		add("Oracle Database", "oracle db", "oracle database", "pl/sql", "plsql");
		add("SQLite", "sqlite");
		add("Elasticsearch", "elasticsearch");
		add("Cassandra", "cassandra");
		add("Firebase", "firebase");
		add("Kafka", "kafka", "apache kafka");
		add("RabbitMQ", "rabbitmq");
		add("Docker", "docker");
		add("Kubernetes", "kubernetes", "k8s");
		add("AWS", "aws", "amazon web services");
		add("Azure", "azure", "microsoft azure");
		add("GCP", "gcp", "google cloud");
		add("Terraform", "terraform");
		add("Jenkins", "jenkins");
		add("GitHub Actions", "github actions");
		add("CI/CD", "ci/cd", "cicd");
		add("Linux", "linux", "unix");
		add("Bash", "bash", "shell scripting");
		add("Nginx", "nginx");
		add("Git", "git");
		add("GitHub", "github");
		add("Postman", "postman");
		add("Jira", "jira");
		add("Data Structures & Algorithms", "data structures", "dsa", "algorithms", "data structures and algorithms");
		add("OOP", "oop", "oops", "object oriented programming", "object-oriented programming");
		add("System Design", "system design", "low level design", "high level design", "lld", "hld");
		add("DBMS", "dbms");
		add("Operating Systems", "operating systems");
		add("Computer Networks", "computer networks");
		add("Machine Learning", "machine learning", "ml");
		add("Deep Learning", "deep learning");
		add("NLP", "nlp", "natural language processing");
		add("Computer Vision", "computer vision", "opencv");
		add("TensorFlow", "tensorflow");
		add("PyTorch", "pytorch");
		add("scikit-learn", "scikit-learn", "sklearn");
		add("Pandas", "pandas");
		add("NumPy", "numpy");
		add("LLMs", "llm", "llms", "large language models", "generative ai", "genai", "gen ai");
		add("RAG", "rag", "retrieval augmented generation", "retrieval-augmented generation");
		add("LangChain", "langchain");
		add("Vector Databases", "vector database", "vector databases", "vector db", "pgvector", "pinecone", "chromadb");
		add("Prompt Engineering", "prompt engineering");
		add("AI Agents", "ai agents", "agentic ai", "langgraph");
		add("Power BI", "power bi", "powerbi");
		add("Tableau", "tableau");
		add("Excel", "excel", "ms excel", "microsoft excel");
		add("Selenium", "selenium");
		add("Manual Testing", "manual testing");
		add("Figma", "figma");
		add("Agile", "agile", "scrum");
		add("Cyber Security", "cyber security", "cybersecurity");
		// Only explicit aliases are searched in free text; canonical names like "Go", "C", "R" are too ambiguous.
		for (Map.Entry<String, String> e : SEARCH_ALIASES.entrySet()) {
			String alias = Pattern.quote(e.getKey());
			PATTERNS.add(Map.entry(Pattern.compile("(?<![a-z0-9+#.])" + alias + "(?![a-z0-9+#])"), e.getValue()));
		}
	}

	private SkillCatalog() {
	}

	private static void add(String canonical, String... aliases) {
		ALIASES.put(canonical.toLowerCase(Locale.ROOT), canonical);
		for (String a : aliases) {
			ALIASES.put(a, canonical);
			SEARCH_ALIASES.put(a, canonical);
		}
	}

	/** Canonical name if known, otherwise the input as-is (unknown skills are kept, not dropped). */
	public static String canonical(String skill) {
		String key = skill.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
		return ALIASES.getOrDefault(key, skill.strip());
	}

	/** Skills literally mentioned in free text, in first-seen order. */
	public static List<String> findIn(String text) {
		String lower = text.toLowerCase(Locale.ROOT);
		Map<Integer, String> byPosition = new java.util.TreeMap<>();
		for (Map.Entry<Pattern, String> p : PATTERNS) {
			Matcher m = p.getKey().matcher(lower);
			if (m.find()) {
				byPosition.putIfAbsent(m.start(), p.getValue());
			}
		}
		Set<String> ordered = new LinkedHashSet<>(byPosition.values());
		return List.copyOf(ordered);
	}

}
