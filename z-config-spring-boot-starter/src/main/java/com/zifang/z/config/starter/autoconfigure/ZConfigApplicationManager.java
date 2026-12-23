package com.zifang.z.config.starter.autoconfigure;

import com.zifang.util.core.meta.Result;
import com.zifang.z.config.client.config.ZConfigService;
import com.zifang.z.config.client.config.listener.ZConfigListener;
import com.zifang.z.config.starter.properties.ZConfigProperties;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.context.properties.ConfigurationPropertiesBean;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Method;
import java.util.Map;

/**
 * 应用配置运行期管理器：
 * <ol>
 *   <li>为启动期加载的应用配置（application 命名空间 / dataId = repo 名）注册长连接监听，
 *       推送到达时原位替换 {@link ZConfigPropertySource} 并通过 {@link Binder} 重新绑定所有
 *       {@code @ConfigurationProperties} bean；</li>
 *   <li>扫描 {@link com.zifang.z.config.starter.ZConfigListener} 注解 bean 并按注解注册监听，
 *       回调方法签名支持 {@code (String)} 或无参。</li>
 * </ol>
 *
 * <p>所有异常只记日志，不影响应用运行。</p>
 */
public class ZConfigApplicationManager implements SmartInitializingSingleton {

    private static final Log log = LogFactory.getLog(ZConfigApplicationManager.class);

    private final ZConfigService zConfigService;
    private final ZConfigProperties props;
    private final ConfigurableEnvironment environment;
    private final ApplicationContext context;

    public ZConfigApplicationManager(ZConfigService zConfigService, ZConfigProperties props,
                                     ConfigurableEnvironment environment, ApplicationContext context) {
        this.zConfigService = zConfigService;
        this.props = props;
        this.environment = environment;
        this.context = context;
    }

    @Override
    public void afterSingletonsInstantiated() {
        registerApplicationListener();
        registerAnnotatedListeners();
    }

    private void registerApplicationListener() {
        ZConfigBootstrapState state = ZConfigBootstrapState.get();
        if (state == null) {
            return;
        }
        try {
            zConfigService.addListener(state.getNamespace(), state.getGroup(), state.getDataId(),
                    content -> applyRemoteContent(state, content));
            log.info("[z-config] 已注册应用配置监听: " + state.getNamespace() + "/" + state.getGroup()
                    + "/" + state.getDataId() + " (启动期生效 keys=" + state.getPropertySource().getSource().size() + ")");
        } catch (Exception e) {
            log.warn("[z-config] 注册应用配置监听失败（忽略）: " + e.getMessage());
        }
    }

    private void applyRemoteContent(ZConfigBootstrapState state, String content) {
        try {
            Map<String, Object> values = ZConfigContentParser.parse(content, "z-config:" + state.getDataId());
            state.getPropertySource().replace(values);
            rebindConfigurationProperties();
            log.info("[z-config] 应用配置已刷新: " + state.getNamespace() + "/" + state.getGroup()
                    + "/" + state.getDataId() + " (" + values.size() + " keys)");
        } catch (Exception e) {
            log.error("[z-config] 刷新应用配置失败: " + e.getMessage(), e);
        }
    }

    private void rebindConfigurationProperties() {
        Binder binder = Binder.get(environment);
        for (ConfigurationPropertiesBean bean : ConfigurationPropertiesBean.getAll(context).values()) {
            String prefix = bean.getAnnotation().prefix();
            if (prefix == null || prefix.isEmpty()) {
                continue;
            }
            try {
                rebind(binder, prefix, bean);
            } catch (Exception e) {
                log.warn("[z-config] 重新绑定 " + prefix + " 失败（忽略）: " + e.getMessage());
            }
        }
    }

    private <T> void rebind(Binder binder, String prefix, ConfigurationPropertiesBean bean) {
        Bindable<?> target = bean.asBindTarget();
        binder.bind(prefix, target);
    }

    private void registerAnnotatedListeners() {
        Map<String, Object> beans;
        try {
            beans = context.getBeansWithAnnotation(com.zifang.z.config.starter.ZConfigListener.class);
        } catch (Exception e) {
            log.warn("[z-config] 扫描 @ZConfigListener bean 失败（忽略）: " + e.getMessage());
            return;
        }
        for (Map.Entry<String, Object> entry : beans.entrySet()) {
            Object bean = entry.getValue();
            try {
                registerAnnotatedListener(entry.getKey(), bean);
            } catch (Exception e) {
                log.warn("[z-config] 注册 @ZConfigListener 失败 [" + entry.getKey() + "]（忽略）: " + e.getMessage());
            }
        }
    }

    private void registerAnnotatedListener(String beanName, Object bean) {
        Class<?> type = AopUtils.getTargetClass(bean);
        com.zifang.z.config.starter.ZConfigListener ann = AnnotatedElementUtils.findMergedAnnotation(
                type, com.zifang.z.config.starter.ZConfigListener.class);
        if (ann == null) {
            return;
        }
        Method callback = findCallbackMethod(type, ann.callbackMethod());
        if (callback == null) {
            log.warn("[z-config] " + type.getName() + " 找不到回调方法 " + ann.callbackMethod() + "，跳过");
            return;
        }
        ReflectionUtils.makeAccessible(callback);
        ZConfigListener listener = newConfig -> invokeCallback(bean, callback, newConfig);
        zConfigService.addListener(ann.group(), ann.dataId(), listener);
        log.info("[z-config] 已注册 @ZConfigListener: " + beanName + " -> " + ann.group() + "/" + ann.dataId());
        if (ann.fireOnInit()) {
            try {
                Result<String> r = zConfigService.getConfig(ann.group(), ann.dataId(), props.getApplication().getTimeoutMs());
                if (r != null && r.isSuccess() && r.getData() != null) {
                    invokeCallback(bean, callback, r.getData());
                }
            } catch (Exception e) {
                log.warn("[z-config] fireOnInit 回调失败 [" + beanName + "]（忽略）: " + e.getMessage());
            }
        }
    }

    private static Method findCallbackMethod(Class<?> type, String name) {
        Method m = ReflectionUtils.findMethod(type, name, String.class);
        if (m == null) {
            m = ReflectionUtils.findMethod(type, name);
        }
        return m;
    }

    private void invokeCallback(Object bean, Method callback, String content) {
        try {
            if (callback.getParameterCount() == 1) {
                callback.invoke(bean, content);
            } else {
                callback.invoke(bean);
            }
        } catch (Throwable t) {
            log.error("[z-config] 回调 " + bean.getClass().getSimpleName() + "." + callback.getName() + " 失败: " + t.getMessage(), t);
        }
    }
}
