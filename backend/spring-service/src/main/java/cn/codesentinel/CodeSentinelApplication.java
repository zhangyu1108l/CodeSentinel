package cn.codesentinel;

import cn.codesentinel.config.GithubAppProperties;
import cn.codesentinel.config.ReviewContextProperties;
import cn.codesentinel.config.ReviewOutboxProperties;
import cn.codesentinel.config.ReviewRulesProperties;
import cn.codesentinel.config.ReviewTaskProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({
        GithubAppProperties.class,
        ReviewTaskProperties.class,
        ReviewContextProperties.class,
        ReviewRulesProperties.class,
        ReviewOutboxProperties.class
})
public class CodeSentinelApplication {

    public static void main(String[] args) {
        SpringApplication.run(CodeSentinelApplication.class, args);
    }
}