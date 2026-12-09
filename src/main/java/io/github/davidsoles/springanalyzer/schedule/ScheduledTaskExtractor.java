package io.github.davidsoles.springanalyzer.schedule;

import io.github.davidsoles.springanalyzer.common.ConstantResolver;
import io.github.davidsoles.springanalyzer.common.ScanOptions;
import io.github.davidsoles.springanalyzer.common.SourceFiles;
import io.github.davidsoles.springanalyzer.common.SourceIndex;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.AnnotationDeclaration;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MemberValuePair;
import com.github.javaparser.ast.expr.NormalAnnotationExpr;
import com.github.javaparser.ast.expr.SingleMemberAnnotationExpr;
import com.github.javaparser.ast.nodeTypes.NodeWithAnnotations;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Extracts Spring scheduled tasks declared with {@code @Scheduled},
 * {@code @Schedules}, or composed annotations containing them.
 *
 * <p>Methods inherited from abstract base classes are attributed to the
 * concrete subclass, mirroring Spring's bean processing. Private and static
 * methods are skipped.</p>
 */
public final class ScheduledTaskExtractor {

    private static final Set<String> SCHEDULE_ATTRIBUTES = Set.of(
            "cron",
            "zone",
            "fixedRate",
            "fixedRateString",
            "fixedDelay",
            "fixedDelayString",
            "initialDelay",
            "initialDelayString",
            "timeUnit");

    private final SourceIndex index;
    private final ConstantResolver resolver;
    private final Path root;
    private final ScanOptions options;

    public ScheduledTaskExtractor(
            SourceIndex index,
            Set<String> warnings,
            Path root,
            ScanOptions options) {
        this.index = index;
        this.resolver = new ConstantResolver(index, warnings);
        this.root = root;
        this.options = options;
    }

    public SchedulingInfo extract() {
        boolean enabled = isSchedulingEnabled();
        List<ScheduledTaskInfo> tasks = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (SourceIndex.TypeInfo type : index.types()) {
            if (!isConcrete(type)) {
                continue;
            }

            for (List<MethodRef> refs : methodRefs(type).values()) {
                for (MethodRef ref : refs) {
                    if (ref.method().isPrivate() || ref.method().isStatic()) {
                        continue;
                    }

                    List<ScheduleSpec> specs = scheduleSpecs(ref.method());
                    if (specs.isEmpty()) {
                        continue;
                    }

                    for (ScheduleSpec spec : specs) {
                        ScheduledTaskInfo task = createTask(type, ref, spec);
                        if (seen.add(dedupeKey(task))) {
                            tasks.add(task);
                        }
                    }
                    break;
                }
            }
        }

        tasks.sort(Comparator.comparing(ScheduledTaskInfo::handler)
                .thenComparing(ScheduledTaskInfo::file)
                .thenComparingInt(ScheduledTaskInfo::line)
                .thenComparing(ScheduledTaskInfo::scheduleType)
                .thenComparing(ScheduledTaskInfo::cron)
                .thenComparing(ScheduledTaskInfo::fixedRate)
                .thenComparing(ScheduledTaskInfo::fixedDelay));

        return new SchedulingInfo(enabled, tasks);
    }

    private ScheduledTaskInfo createTask(
            SourceIndex.TypeInfo concrete,
            MethodRef ref,
            ScheduleSpec spec) {

        String cron = present(stringAttribute(spec, "cron"));
        String fixedRate = firstPresent(
                numberAttribute(spec, "fixedRate"),
                stringAttribute(spec, "fixedRateString"));
        String fixedDelay = firstPresent(
                numberAttribute(spec, "fixedDelay"),
                stringAttribute(spec, "fixedDelayString"));
        String initialDelay = firstPresent(
                numberAttribute(spec, "initialDelay"),
                stringAttribute(spec, "initialDelayString"));
        String zone = present(stringAttribute(spec, "zone"));
        String timeUnit = timeUnitAttribute(spec);

        String scheduleType;
        if (!cron.isEmpty()) {
            scheduleType = "cron";
        } else if (!fixedRate.isEmpty()) {
            scheduleType = "fixed-rate";
        } else if (!fixedDelay.isEmpty()) {
            scheduleType = "fixed-delay";
        } else {
            scheduleType = "unknown";
        }

        return new ScheduledTaskInfo(
                concrete.simpleName() + "#" + ref.method().getNameAsString(),
                concrete.fqn(),
                ref.method().getNameAsString(),
                ref.declaringType().fqn(),
                spec.annotationName(),
                scheduleType,
                cron,
                fixedRate,
                fixedDelay,
                initialDelay,
                zone,
                timeUnit,
                displayFile(ref.declaringType().unit().file()),
                lineOf(spec.origin(), ref.method()),
                methodLine(ref.method()));
    }

    private List<ScheduleSpec> scheduleSpecs(MethodDeclaration method) {
        List<ScheduleSpec> specs = new ArrayList<>();
        for (AnnotationExpr annotation : method.getAnnotations()) {
            specs.addAll(findScheduleSpecs(annotation, new HashSet<>()));
        }

        Map<String, ScheduleSpec> unique = new LinkedHashMap<>();
        for (ScheduleSpec spec : specs) {
            unique.putIfAbsent(specKey(spec, method), spec);
        }
        return new ArrayList<>(unique.values());
    }

    private List<ScheduleSpec> findScheduleSpecs(
            AnnotationExpr annotation,
            Set<String> visited) {

        String name = SourceIndex.simpleName(annotation.getNameAsString());

        if (name.equals("Scheduled")) {
            return List.of(new ScheduleSpec(attributesOf(annotation), name, annotation));
        }

        if (!visited.add(name)) {
            return List.of();
        }

        if (name.equals("Schedules")) {
            List<ScheduleSpec> result = new ArrayList<>();
            for (Expression expression : memberValues(annotation, "value")) {
                for (Expression value : flatten(expression)) {
                    if (!(value instanceof AnnotationExpr nested)) {
                        continue;
                    }
                    for (ScheduleSpec spec : findScheduleSpecs(nested, new HashSet<>(visited))) {
                        result.add(new ScheduleSpec(spec.attributes(), name, nested));
                    }
                }
            }
            return result;
        }

        List<ScheduleSpec> result = new ArrayList<>();
        CompilationUnit unit = compilationUnitOf(annotation);
        if (unit == null) {
            return result;
        }

        for (AnnotationDeclaration declaration : index.annotationDeclarations(unit, annotation.getNameAsString())) {
            List<ScheduleSpec> meta = new ArrayList<>();
            for (AnnotationExpr metaAnnotation : declaration.getAnnotations()) {
                meta.addAll(findScheduleSpecs(metaAnnotation, new HashSet<>(visited)));
            }
            if (meta.isEmpty()) {
                continue;
            }

            Map<String, Expression> useAttributes = attributesOf(annotation);
            for (ScheduleSpec spec : meta) {
                Map<String, Expression> merged = new LinkedHashMap<>(spec.attributes());
                useAttributes.forEach((key, value) -> {
                    if (SCHEDULE_ATTRIBUTES.contains(key)) {
                        merged.put(key, value);
                    }
                });
                result.add(new ScheduleSpec(merged, name, annotation));
            }
        }
        return result;
    }

    private String stringAttribute(ScheduleSpec spec, String name) {
        Expression expression = spec.attributes().get(name);
        if (expression == null) {
            return "";
        }
        return resolver.resolveOrRaw(expression, spec.origin());
    }

    private static String numberAttribute(ScheduleSpec spec, String name) {
        Expression expression = spec.attributes().get(name);
        return expression == null ? "" : expression.toString();
    }

    private static String timeUnitAttribute(ScheduleSpec spec) {
        Expression expression = spec.attributes().get("timeUnit");
        return expression == null ? "" : SourceIndex.simpleName(expression.toString());
    }

    private static String firstPresent(String first, String second) {
        if (isPresent(first)) {
            return first;
        }
        if (isPresent(second)) {
            return second;
        }
        return "";
    }

    private static String present(String value) {
        return isPresent(value) ? value : "";
    }

    private static boolean isPresent(String value) {
        return value != null && !value.isBlank() && !value.equals("-1");
    }

    private boolean isSchedulingEnabled() {
        for (SourceIndex.TypeInfo type : index.types()) {
            if (hasAnnotation(type.declaration(), "EnableScheduling", new HashSet<>())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnnotation(NodeWithAnnotations<?> node, String target, Set<String> visited) {
        for (AnnotationExpr annotation : node.getAnnotations()) {
            if (SourceIndex.simpleName(annotation.getNameAsString()).equals(target)) {
                return true;
            }
        }

        CompilationUnit unit = compilationUnitOf(node);
        if (unit == null) {
            return false;
        }

        for (AnnotationExpr annotation : node.getAnnotations()) {
            String name = SourceIndex.simpleName(annotation.getNameAsString());
            if (!visited.add(name)) {
                continue;
            }
            for (AnnotationDeclaration declaration : index.annotationDeclarations(unit, annotation.getNameAsString())) {
                if (hasAnnotation(declaration, target, visited)) {
                    return true;
                }
            }
        }
        return false;
    }

    private Map<String, List<MethodRef>> methodRefs(SourceIndex.TypeInfo concrete) {
        Map<String, List<MethodRef>> methods = new LinkedHashMap<>();
        for (SourceIndex.TypeInfo type : index.hierarchy(concrete)) {
            for (BodyDeclaration<?> member : type.declaration().getMembers()) {
                if (member instanceof MethodDeclaration method) {
                    methods.computeIfAbsent(methodKey(method), key -> new ArrayList<>())
                            .add(new MethodRef(method, type));
                }
            }
        }
        return methods;
    }

    private static String methodKey(MethodDeclaration method) {
        return method.getNameAsString() + "(" + method.getParameters().stream()
                .map(parameter -> parameter.getType().asString())
                .collect(Collectors.joining(",")) + ")";
    }

    private static boolean isConcrete(SourceIndex.TypeInfo type) {
        TypeDeclaration<?> declaration = type.declaration();
        if (declaration instanceof ClassOrInterfaceDeclaration classDeclaration) {
            return !classDeclaration.isInterface() && !classDeclaration.isAbstract();
        }
        return declaration instanceof RecordDeclaration;
    }

    private static String specKey(ScheduleSpec spec, MethodDeclaration method) {
        String attributes = spec.attributes().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining(","));
        return spec.annotationName() + "|" + lineOf(spec.origin(), method) + "|" + attributes;
    }

    private static String dedupeKey(ScheduledTaskInfo task) {
        return task.handler() + "|" + task.file() + ":" + task.line() + "|"
                + task.annotation() + "|" + task.scheduleType() + "|"
                + task.cron() + "|" + task.fixedRate() + "|" + task.fixedDelay() + "|"
                + task.initialDelay() + "|" + task.zone() + "|" + task.timeUnit();
    }

    private static Map<String, Expression> attributesOf(AnnotationExpr annotation) {
        Map<String, Expression> attributes = new LinkedHashMap<>();
        if (annotation instanceof NormalAnnotationExpr normal) {
            for (MemberValuePair pair : normal.getPairs()) {
                attributes.put(pair.getNameAsString(), pair.getValue());
            }
        } else if (annotation instanceof SingleMemberAnnotationExpr single) {
            attributes.put("value", single.getMemberValue());
        }
        return attributes;
    }

    private static List<Expression> memberValues(AnnotationExpr annotation, String... names) {
        Set<String> wanted = Set.of(names);
        List<Expression> result = new ArrayList<>();

        if (annotation instanceof SingleMemberAnnotationExpr single && wanted.contains("value")) {
            result.add(single.getMemberValue());
        } else if (annotation instanceof NormalAnnotationExpr normal) {
            for (MemberValuePair pair : normal.getPairs()) {
                if (wanted.contains(pair.getNameAsString())) {
                    result.add(pair.getValue());
                }
            }
        }
        return result;
    }

    private static List<Expression> flatten(Expression expression) {
        if (expression instanceof ArrayInitializerExpr array) {
            return new ArrayList<>(array.getValues());
        }
        return List.of(expression);
    }

    private static int methodLine(MethodDeclaration method) {
        return method.getBegin().map(position -> position.line).orElse(-1);
    }

    private static int lineOf(Node node, MethodDeclaration fallback) {
        return node.getBegin().map(position -> position.line).orElse(methodLine(fallback));
    }

    private static CompilationUnit compilationUnitOf(Node node) {
        return node.findCompilationUnit().orElse(null);
    }

    private static CompilationUnit compilationUnitOf(NodeWithAnnotations<?> node) {
        return node instanceof Node astNode ? compilationUnitOf(astNode) : null;
    }

    private String displayFile(Path file) {
        return SourceFiles.display(root, options, file);
    }

    private record MethodRef(MethodDeclaration method, SourceIndex.TypeInfo declaringType) {
    }

    private record ScheduleSpec(
            Map<String, Expression> attributes,
            String annotationName,
            AnnotationExpr origin) {
    }
}
