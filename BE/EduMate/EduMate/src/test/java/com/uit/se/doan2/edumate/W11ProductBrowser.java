package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

import org.springframework.jdbc.core.JdbcTemplate;

/** A browser click submits the measured C12 run on the test HTTP server. */
final class W11ProductBrowser implements AutoCloseable {
    private final Process process;

    private W11ProductBrowser(Process process) {
        this.process = process;
    }

    static W11ProductBrowser start(String slot, String username, String password, LocalDate week, Instant now)
            throws Exception {
        var script = Path.of("../../..", "FE", "scripts", "w11-product-browser.cjs").toRealPath();
        var builder = new ProcessBuilder("node", script.toString(), slot, username, week.toString(), now.toString());
        builder.environment().put("W11_BROWSER_PASSWORD", password);
        builder.redirectErrorStream(true);
        builder.redirectOutput(Path.of(System.getenv("W11_DIR"), slot + "-browser.log").toFile());
        return new W11ProductBrowser(builder.start());
    }

    long awaitAdmission(JdbcTemplate jdbc, long owner) throws InterruptedException {
        long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        while (process.isAlive() && System.nanoTime() < limit) {
            var ids = jdbc.queryForList("select id from planning_run where owner_id=?", Long.class, owner);
            if (!ids.isEmpty()) {
                assertThat(ids).hasSize(1);
                return ids.getFirst();
            }
            Thread.sleep(10);
        }
        throw new AssertionError("C12 admission missing. See browser JSON and log.");
    }

    void awaitRender() throws InterruptedException {
        assertThat(process.waitFor(80, TimeUnit.SECONDS)).as("C12 browser process completed").isTrue();
        assertThat(process.exitValue()).as("C12 browser checks. See browser JSON and log.").isZero();
    }

    @Override
    public void close() {
        if (process.isAlive()) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
        }
    }
}
