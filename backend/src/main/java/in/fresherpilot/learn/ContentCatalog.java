package in.fresherpilot.learn;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Read-only view of the curated learning content in /content (packaged into the jar under content/). The frontend
 * bundles the same JSON, so both sides agree on roadmap and step ids.
 */
@Component
public class ContentCatalog {

	public record Resource(String title, String url, String type) {
	}

	public record Step(String id, String title, String description, List<Resource> resources) {
	}

	public record Roadmap(String id, String title, String summary, String level, int estHours, List<String> skills,
			List<Step> steps) {

		public Optional<Step> step(String stepId) {
			return steps.stream().filter(s -> s.id().equals(stepId)).findFirst();
		}

	}

	/** How to learn one skill: a roadmap when one covers it, plus any extra free resources. */
	public record LearnRef(String roadmapId, List<Resource> resources) {
	}

	private final Map<String, Roadmap> roadmaps = new LinkedHashMap<>();

	private final Map<String, String> roadmapBySkill = new LinkedHashMap<>();

	private final Map<String, List<Resource>> skillResources = new LinkedHashMap<>();

	ContentCatalog(JsonMapper json) throws IOException {
		var resolver = new PathMatchingResourcePatternResolver();
		List<Roadmap> loaded = new ArrayList<>();
		for (org.springframework.core.io.Resource r : resolver.getResources("classpath:content/roadmaps/*.json")) {
			try (InputStream in = r.getInputStream()) {
				loaded.add(json.readValue(in, Roadmap.class));
			}
		}
		loaded.sort(Comparator.comparing(Roadmap::id));
		for (Roadmap rm : loaded) {
			roadmaps.put(rm.id(), rm);
			for (String skill : rm.skills()) {
				roadmapBySkill.putIfAbsent(skill.toLowerCase(Locale.ROOT), rm.id());
			}
		}
		org.springframework.core.io.Resource skillsFile = resolver.getResource("classpath:content/skills.json");
		if (skillsFile.exists()) {
			try (InputStream in = skillsFile.getInputStream()) {
				JsonNode root = json.readTree(in);
				for (String key : root.propertyNames()) {
					if (key.startsWith("_")) {
						continue;
					}
					List<Resource> list = new ArrayList<>();
					for (JsonNode n : root.get(key)) {
						list.add(json.treeToValue(n, Resource.class));
					}
					skillResources.put(key.toLowerCase(Locale.ROOT), List.copyOf(list));
				}
			}
		}
		if (roadmaps.isEmpty()) {
			throw new IllegalStateException("No learning content found on the classpath (content/roadmaps/*.json)");
		}
	}

	public List<Roadmap> roadmaps() {
		return List.copyOf(roadmaps.values());
	}

	public Optional<Roadmap> roadmap(String id) {
		return Optional.ofNullable(roadmaps.get(id));
	}

	/** Never empty: unknown skills fall back to a YouTube beginner search (always free). */
	public LearnRef learnFor(String skill) {
		String key = skill.toLowerCase(Locale.ROOT);
		String roadmapId = roadmapBySkill.get(key);
		List<Resource> resources = skillResources.getOrDefault(key, List.of());
		if (roadmapId == null && resources.isEmpty()) {
			String q = java.net.URLEncoder.encode(skill + " tutorial for beginners", java.nio.charset.StandardCharsets.UTF_8);
			resources = List.of(new Resource("Free " + skill + " tutorials on YouTube",
					"https://www.youtube.com/results?search_query=" + q, "video"));
		}
		return new LearnRef(roadmapId, resources);
	}

	Map<String, List<Resource>> skillResources() {
		return skillResources;
	}

}
