package cn.codesentinel;

import cn.codesentinel.gitrepo.TrackedRepositoryRepository;
import cn.codesentinel.rule.ReviewRuleExecutionRepository;
import cn.codesentinel.rule.RuleDefinitionRepository;
import cn.codesentinel.rule.RuleRepositoryBindingRepository;
import cn.codesentinel.rule.RuleSetItemRepository;
import cn.codesentinel.rule.RuleSetRepository;
import cn.codesentinel.rule.RuleSnapshotItemRepository;
import cn.codesentinel.rule.RuleSnapshotRepository;
import cn.codesentinel.statistics.ReviewStatisticsRepository;
import cn.codesentinel.task.ReviewCommentRepository;
import cn.codesentinel.task.ReviewFindingRepository;
import cn.codesentinel.task.ReviewReportRepository;
import cn.codesentinel.task.ReviewResultDeliveryRepository;
import cn.codesentinel.task.ReviewTaskOutboxRepository;
import cn.codesentinel.task.ReviewTaskRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {
        "review.context.internal-token=test-internal-token",
        "review.outbox.enabled=false",
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration"
})
class CodeSentinelApplicationTests {

    @MockBean
    private ReviewTaskRepository reviewTaskRepository;

    @MockBean
    private ReviewTaskOutboxRepository reviewTaskOutboxRepository;

    @MockBean
    private ReviewResultDeliveryRepository reviewResultDeliveryRepository;

    @MockBean
    private ReviewReportRepository reviewReportRepository;

    @MockBean
    private ReviewFindingRepository reviewFindingRepository;

    @MockBean
    private ReviewCommentRepository reviewCommentRepository;

    @MockBean
    private ReviewStatisticsRepository reviewStatisticsRepository;

    @MockBean
    private TrackedRepositoryRepository trackedRepositoryRepository;

    @MockBean
    private RuleDefinitionRepository ruleDefinitionRepository;

    @MockBean
    private RuleSetRepository ruleSetRepository;

    @MockBean
    private RuleSetItemRepository ruleSetItemRepository;

    @MockBean
    private RuleRepositoryBindingRepository ruleRepositoryBindingRepository;

    @MockBean
    private RuleSnapshotRepository ruleSnapshotRepository;

    @MockBean
    private RuleSnapshotItemRepository ruleSnapshotItemRepository;

    @MockBean
    private ReviewRuleExecutionRepository reviewRuleExecutionRepository;

    @MockBean
    private StringRedisTemplate stringRedisTemplate;

    @MockBean
    private TransactionTemplate transactionTemplate;

    @Test
    void contextLoads() {
    }
}
