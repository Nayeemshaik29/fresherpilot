package in.fresherpilot.queue;

/** Implement as a Spring bean to process one task type. Throwing schedules a retry with backoff. */
public interface TaskHandler {

	String type();

	void handle(String payload) throws Exception;

}
