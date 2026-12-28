package w11;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.PlanningProvider;
import tools.jackson.databind.json.JsonMapper;

/** Loaded only by the T08 runner. The real provider and engine process both runs. */
@Configuration
public class FallbackFault {
    @Bean
    static BeanPostProcessor invalidFallbackInput() {
        Path marker = Path.of(System.getenv("W11_INVALID_FALLBACK"));
        Path evidence = Path.of(System.getenv("W11_EVIDENCE"), "invalid-engine.json");
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                if (!(bean instanceof PlanningProvider)) {
                    return bean;
                }
                var proxy = new ProxyFactory(bean);
                proxy.setProxyTargetClass(true);
                proxy.addAdvice((MethodInterceptor) invocation -> {
                    if (!"fallback".equals(invocation.getMethod().getName()) || !Files.exists(marker)) {
                        return invocation.proceed();
                    }
                    var args = invocation.getArguments();
                    var snapshot = (PlanningSnapshot) args[0];
                    var start = snapshot.weekStart().plusWeeks(1).atTime(12, 0);
                    var impossible = new PlanningSnapshot.Allocation(1L, snapshot.tasks().getFirst().id(),
                            start, start.plusMinutes(5), true, false);
                    args[0] = new PlanningSnapshot(snapshot.ownerId(), snapshot.weekStart(), snapshot.cutoff(),
                            snapshot.zone(), snapshot.rulesVersion(), snapshot.dailyCapMinutes(),
                            snapshot.preferredDurationMinutes(), snapshot.preferredPeriod(),
                            snapshot.unavailable(), snapshot.tasks(), List.of(impossible));
                    var result = (PlanningEngine.Result) invocation.proceed();
                    var record = Map.of("injection", "protected session outside the week and shorter than 30 minutes",
                            "week", snapshot.weekStart().toString(), "start", start.toString(),
                            "end", impossible.end().toString(), "valid", result.valid(),
                            "allocations", result.allocations().size(), "violations", result.violations());
                    Files.writeString(evidence, JsonMapper.builder().build().writeValueAsString(record));
                    return result;
                });
                return proxy.getProxy();
            }
        };
    }
}
