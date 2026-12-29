package com.erikj.grid.infrastructure.config;

import com.erikj.grid.application.port.in.ResolveGridUseCase;
import com.erikj.grid.application.port.in.SaveGridUseCase;
import com.erikj.grid.application.port.out.GridStorePort;
import com.erikj.grid.application.port.out.ProductCatalogPort;
import com.erikj.grid.application.port.out.StockPort;
import com.erikj.grid.application.service.ResolveGridService;
import com.erikj.grid.application.service.SaveGridService;
import com.erikj.grid.domain.service.GridResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class ApplicationConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public GridResolver gridResolver() {
        return new GridResolver();
    }

    @Bean
    public SaveGridUseCase saveGridUseCase(GridStorePort gridStore, ProductCatalogPort catalog, Clock clock) {
        return new SaveGridService(gridStore, catalog, clock);
    }

    @Bean
    public ResolveGridUseCase resolveGridUseCase(
            GridStorePort gridStore, ProductCatalogPort catalog, StockPort stock, GridResolver resolver, Clock clock
    ) {
        return new ResolveGridService(gridStore, catalog, stock, resolver, clock);
    }
}
