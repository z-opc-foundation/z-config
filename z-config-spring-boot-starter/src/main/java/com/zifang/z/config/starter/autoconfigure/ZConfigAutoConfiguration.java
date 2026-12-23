package com.zifang.z.config.starter.autoconfigure;

import com.zifang.util.core.meta.Result;
import com.zifang.z.config.client.config.ZConfigFactory;
import com.zifang.z.config.client.config.ZConfigService;
import com.zifang.z.config.client.feature.FeatureFlagService;
import com.zifang.z.config.client.naming.ZNamingService;
import com.zifang.z.config.starter.properties.ZConfigProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfigureOrder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;

import java.util.Properties;

/**
 * Z-Config Spring Boot 自动配置。
 *
 * <p>当 {@code z.config.enabled=true} 且 classpath 含 {@link ZConfigService} 时激活,
 * 自动创建 {@link ZConfigService} + {@link ZNamingService} 两个 bean.</p>
 *
 * <p>典型用法:</p>
 * <pre>
 * {@literal @}Autowired private ZConfigService zconfig;
 * {@literal @}Autowired private ZNamingService znaming;
 * </pre>
 */
@Configuration
@ConditionalOnClass({ZConfigService.class, ZNamingService.class})
@ConditionalOnProperty(prefix = "z.config", name = "enabled", havingValue = "true")
@AutoConfigureOrder(Integer.MIN_VALUE + 100)
@EnableConfigurationProperties(ZConfigProperties.class)
public class ZConfigAutoConfiguration {

    @ConditionalOnMissingBean
    @Bean(name = "zConfigClientService")
    public ZConfigService zConfigService(ZConfigProperties props) {
        Properties p = toProperties(props);
        return ZConfigFactory.createConfigService(p);
    }

    @ConditionalOnMissingBean
    @Bean(name = "zNamingClientService")
    public ZNamingService zNamingService(ZConfigProperties props) {
        Properties p = toProperties(props);
        return ZConfigFactory.createNamingService(p);
    }

    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "z.config.naming", name = "auto-register", havingValue = "true", matchIfMissing = true)
    @Bean
    public ZNamingAutoRegistrar zNamingAutoRegistrar(
            @Qualifier("zNamingClientService") ZNamingService zNamingService,
            ZConfigProperties props,
            Environment environment) {
        return new ZNamingAutoRegistrar(zNamingService, props, environment);
    }

    @ConditionalOnMissingBean
    @Bean
    public ZConfigApplicationManager zConfigApplicationManager(
            @Qualifier("zConfigClientService") ZConfigService zConfigService,
            ZConfigProperties props,
            ConfigurableEnvironment environment,
            ApplicationContext applicationContext) {
        return new ZConfigApplicationManager(zConfigService, props, environment, applicationContext);
    }

    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "z.config.feature-flag", name = "enabled", havingValue = "true", matchIfMissing = true)
    @Bean(name = "zFeatureFlagService")
    public FeatureFlagService zFeatureFlagService(
            @Qualifier("zConfigClientService") ZConfigService zConfigService,
            ZConfigProperties props) {
        ZConfigProperties.FeatureFlag ff = props.getFeatureFlag();
        return new FeatureFlagService(() -> {
            Result<String> r = zConfigService.getConfig(ff.getGroup(), ff.getDataId(), 3000L);
            return r != null && r.isSuccess() ? r.getData() : null;
        }, ff.getRefreshIntervalMs());
    }

    private static Properties toProperties(ZConfigProperties props) {
        Properties p = new Properties();
        if (props.getServerAddr() != null) p.setProperty("serverAddr", props.getServerAddr());
        p.setProperty("namespace", props.getNamespace());
        if (props.getUsername() != null) p.setProperty("username", props.getUsername());
        if (props.getPassword() != null) p.setProperty("password", props.getPassword());
        if (props.getInternalToken() != null) p.setProperty("internalToken", props.getInternalToken());
        return p;
    }
}
