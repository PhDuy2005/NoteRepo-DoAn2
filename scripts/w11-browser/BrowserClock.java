package w11;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.springframework.beans.factory.config.BeanDefinitionHolder;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.DependencyDescriptor;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.ContextAnnotationAutowireCandidateResolver;

@Configuration
public class BrowserClock {
    @Bean
    Clock fixtureClock() {
        return new AdjustableClock(Path.of(System.getenv("W11_CLOCK_FILE")), ZoneOffset.UTC);
    }

    @Bean
    static BeanFactoryPostProcessor clockRouting() {
        return factory -> ((DefaultListableBeanFactory) factory).setAutowireCandidateResolver(
                new ContextAnnotationAutowireCandidateResolver() {
                    @Override
                    public boolean isAutowireCandidate(BeanDefinitionHolder holder, DependencyDescriptor dependency) {
                        if (dependency.getDependencyType() == Clock.class) {
                            String owner = dependency.getMember().getDeclaringClass().getPackageName();
                            boolean auth = owner.startsWith("com.uit.se.doan2.edumate.security")
                                    || owner.startsWith("com.uit.se.doan2.edumate.user");
                            String name = auth ? "clock" : "fixtureClock";
                            return holder.getBeanName().equals(name);
                        }
                        return super.isAutowireCandidate(holder, dependency);
                    }
                });
    }

    private static final class AdjustableClock extends Clock {
        private final Path offsetFile;
        private final ZoneId zone;

        private AdjustableClock(Path offsetFile, ZoneId zone) {
            this.offsetFile = offsetFile;
            this.zone = zone;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId newZone) {
            return new AdjustableClock(offsetFile, newZone);
        }

        @Override
        public Instant instant() {
            try {
                long offset = Long.parseLong(Files.readString(offsetFile).trim());
                return Instant.now().plusMillis(offset);
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }
    }
}
