package com.uit.se.doan2.edumate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import org.springframework.boot.builder.SpringApplicationBuilder;

import com.uit.se.doan2.edumate.planning.service.PlanningWorkerTransactions;

/** Dedicated child JVM. Parent kills this process after the committed claim, before publication. */
final class W11ClaimProcess {
    private W11ClaimProcess() {}

    public static void main(String[] args) throws Exception {
        var dir = Path.of(System.getenv("W11_DIR"));
        try (var app = new SpringApplicationBuilder(EduMateApplication.class)
                .profiles("test").initializers(new CourseTestDatasourceInitializer())
                .run("--server.address=127.0.0.1", "--server.port=0", "--edumate.planning.worker-enabled=false",
                        "--edumate.planning.strategy=DETERMINISTIC", "--spring.devtools.restart.enabled=false")) {
            var worker = app.getBean(PlanningWorkerTransactions.class);
            var claim = worker.claim();
            if (claim == null || claim.id() != Long.parseLong(args[0])) {
                throw new IllegalStateException("Unexpected queue head");
            }
            Files.writeString(dir.resolve("claimed.txt"), args[0], StandardOpenOption.CREATE_NEW);
            Thread.sleep(120_000);
        }
    }
}
