package com.qcby.agent.tool;

import com.qcby.agent.dto.ToolDefinition;
import com.qcby.agent.dto.ToolDefinition.ToolParameter;
import com.qcby.agent.enums.ToolCategory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class ToolRegistry {

    @Autowired
    private ApplicationContext applicationContext;

    private final Map<String, ToolDefinition> toolDefinitions = new ConcurrentHashMap<>();
    private final Map<String, ToolMethod> toolMethods = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        Map<String, Object> beansWithToolAnnotation = findBeansWithToolAnnotation();
        for (Map.Entry<String, Object> entry : beansWithToolAnnotation.entrySet()) {
            registerBean(entry.getValue());
        }
        log.info("Registered {} tools", toolDefinitions.size());
    }

    private Map<String, Object> findBeansWithToolAnnotation() {
        Map<String, Object> result = new ConcurrentHashMap<>();
        String[] beanNames = applicationContext.getBeanDefinitionNames();
        for (String beanName : beanNames) {
            try {
                Object bean = applicationContext.getBean(beanName);
                if (hasToolMethod(bean)) {
                    result.put(beanName, bean);
                }
            } catch (Exception e) {
                log.debug("Skipping bean {} due to error: {}", beanName, e.getMessage());
            }
        }
        return result;
    }

    private boolean hasToolMethod(Object bean) {
        Method[] methods = bean.getClass().getDeclaredMethods();
        for (Method method : methods) {
            if (method.isAnnotationPresent(Tool.class)) {
                return true;
            }
        }
        return false;
    }

    public void registerBean(Object bean) {
        Method[] methods = bean.getClass().getDeclaredMethods();
        for (Method method : methods) {
            Tool annotation = method.getAnnotation(Tool.class);
            if (annotation != null) {
                ToolDefinition definition = buildDefinition(annotation, method);
                toolDefinitions.put(definition.getName(), definition);
                toolMethods.put(definition.getName(), new ToolMethod(bean, method));
                log.info("Registered tool: {}", definition.getName());
            }
        }
    }

    private ToolDefinition buildDefinition(Tool annotation, Method method) {
        ToolDefinition definition = new ToolDefinition();
        definition.setName(annotation.name());
        definition.setDescription(annotation.description());
        definition.setCategory(annotation.category());
        definition.setRequiredRoles(java.util.Arrays.asList(annotation.requiredRoles()));
        definition.setTimeoutSeconds(annotation.timeout());

        List<ToolParameter> parameters = new ArrayList<>();
        for (Parameter param : method.getParameters()) {
            ToolParameter parameter = new ToolParameter();
            parameter.setName(param.getName());
            parameter.setType(param.getType().getSimpleName());
            parameter.setRequired(true);
            parameters.add(parameter);
        }
        definition.setParameters(parameters);

        return definition;
    }

    public ToolDefinition getTool(String name) {
        return toolDefinitions.get(name);
    }

    public List<ToolDefinition> getAllTools() {
        return new ArrayList<>(toolDefinitions.values());
    }

    public ToolMethod getToolMethod(String name) {
        return toolMethods.get(name);
    }

    public boolean hasTool(String name) {
        return toolDefinitions.containsKey(name);
    }

    public String getToolsAsJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("[\n");
        List<ToolDefinition> tools = getAllTools();
        for (int i = 0; i < tools.size(); i++) {
            ToolDefinition tool = tools.get(i);
            sb.append("  {\n");
            sb.append("    \"name\": \"").append(tool.getName()).append("\",\n");
            sb.append("    \"description\": \"").append(tool.getDescription()).append("\",\n");
            sb.append("    \"parameters\": {\n");
            for (int j = 0; j < tool.getParameters().size(); j++) {
                ToolParameter param = tool.getParameters().get(j);
                sb.append("      \"").append(param.getName()).append("\": {\n");
                sb.append("        \"type\": \"").append(param.getType()).append("\",\n");
                sb.append("        \"description\": \"").append(param.getDescription()).append("\",\n");
                sb.append("        \"required\": ").append(param.getRequired()).append("\n");
                sb.append("      }");
                if (j < tool.getParameters().size() - 1) {
                    sb.append(",");
                }
                sb.append("\n");
            }
            sb.append("    }\n");
            sb.append("  }");
            if (i < tools.size() - 1) {
                sb.append(",");
            }
            sb.append("\n");
        }
        sb.append("]");
        return sb.toString();
    }
}
