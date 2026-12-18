package com.newsflow;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@ActiveProfiles("test")
class NewsflowBackendApplicationTests {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    void contextLoadsOnIsolatedTestDatabase() {
        assertEquals("newsflow_test", mongoTemplate.getDb().getName());
    }
}
