
package com.sangam.sangamdairybackend.config;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;

@Configuration
@Profile("prod")
public class ProductionHttpsConfig {

    @Bean
    public FilterRegistrationBean<Filter>
            productionHttpsFilter() {

        Filter filter = (request, response, chain) -> {

            HttpServletRequest httpRequest =
                    (HttpServletRequest) request;

            HttpServletResponse httpResponse =
                    (HttpServletResponse) response;

            if (!httpRequest.isSecure()) {

                httpResponse.setStatus(
                        HttpServletResponse.SC_FORBIDDEN);

                httpResponse.setContentType(
                        "application/json");

                httpResponse.setHeader(
                        "Cache-Control", "no-store");

                httpResponse.getWriter().write(
                        "{\"message\":\"HTTPS is required\"}"
                );

                return;
            }

            httpResponse.setHeader(
                    "Strict-Transport-Security",
                    "max-age=31536000"
            );

            chain.doFilter(request, response);
        };

        FilterRegistrationBean<Filter> registration =
                new FilterRegistrationBean<>();

        registration.setFilter(filter);
        registration.addUrlPatterns("/*");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.setName("productionHttpsFilter");

        return registration;
    }
}
