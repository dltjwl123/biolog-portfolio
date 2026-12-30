package com.biolog.biologserver.contentdeletion;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
public class ContentDeletionConfiguration {
    @Bean(name = "contentDeletionExecutor", destroyMethod = "close")
    ExecutorService contentDeletionExecutor() { return Executors.newVirtualThreadPerTaskExecutor(); }
}
