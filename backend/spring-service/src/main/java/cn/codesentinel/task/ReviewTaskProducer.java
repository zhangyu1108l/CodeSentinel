package cn.codesentinel.task;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class ReviewTaskProducer {

    private static final Logger log = LoggerFactory.getLogger(ReviewTaskProducer.class);

    private static final String TASK_QUEUE_KEY = "codesentinel:review:tasks";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public ReviewTaskProducer(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * Publishes one already-serialized outbox payload. The payload is
     * written by {@link ReviewTaskService} in the task transaction, so
     * this method only performs the Redis call.
     */
    public void publishPayload(String json) {
        try {
            redisTemplate.opsForList().rightPush(TASK_QUEUE_KEY, json);
            log.info("Published task message to Redis: key={}", TASK_QUEUE_KEY);
        } catch (Exception e) {
            log.error("Failed to publish task message to Redis", e);
            throw new RuntimeException("Failed to publish task to Redis", e);
        }
    }

    public void publish(ReviewTask task) {
        ReviewTaskMessage message = ReviewTaskMessage.from(task);
        try {
            publishPayload(objectMapper.writeValueAsString(message));
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to serialize task {} for Redis", task.getId(), e);
            throw new RuntimeException("Failed to publish task to Redis: "
                    + task.getId(), e);
        }
    }
}