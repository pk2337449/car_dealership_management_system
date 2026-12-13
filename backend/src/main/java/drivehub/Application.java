package drivehub;

import java.util.Map;
import javax.sql.DataSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.SQLExceptionSubclassTranslator;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.config.annotation.*;

@SpringBootApplication
@RestController
public class Application implements WebMvcConfigurer {
    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }

    @Bean
    JdbcTemplate jdbcTemplate(DataSource dataSource) {
        var template = new JdbcTemplate(dataSource);
        var fallback = new SQLExceptionSubclassTranslator();
        template.setExceptionTranslator((task, sql, ex) -> {
            // SQLite extended result codes retain the primary code in the low byte.
            if ((ex.getErrorCode() & 0xff) == 19)
                return new DataIntegrityViolationException("SQLite constraint violation", ex);
            return fallback.translate(task, sql, ex);
        });
        return template;
    }

    @GetMapping({"/", "/health", "/healthz", "/api/health"})
    Map<String,String> health() {
        return Map.of("status", "healthy", "message", "Car Dealership API is operational");
    }

    @Override public void addViewControllers(ViewControllerRegistry views) {
        views.addViewController("/docs").setViewName("forward:/docs.html");
        views.addViewController("/redoc").setViewName("forward:/redoc.html");
        views.addViewController("/docs/oauth2-redirect").setViewName("forward:/oauth.html");
    }

    @Override public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**").allowedOriginPatterns("*").allowedMethods("*")
                .allowedHeaders("*").allowCredentials(true);
    }
}
