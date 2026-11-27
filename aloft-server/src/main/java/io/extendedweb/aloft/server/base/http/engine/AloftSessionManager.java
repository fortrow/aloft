package io.extendedweb.aloft.server.base.http.engine;

import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib.model.AloftModelObject;
import io.extendedweb.aloft.lib.modules.AloftModuleMiddleware;
import io.extendedweb.aloft.lib.modules.AloftModuleRegistry;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiPredicate;

/**
 * Per-session authentication, middleware enforcement ({@code through auth}, {@code guest},
 * {@code admin}, {@code role:<name>}), and per-session static variable scoping.
 *
 * <p>When a model static field (e.g. {@code User::name}) is updated for a specific user record,
 * only the matching user's session(s) have their static revision bumped and receive a
 * {@code staticUpdated} notification — other users' sessions keep {@code staticCacheHit: true}
 * with zero redundant database fetches.
 */
public final class AloftSessionManager {

    public static final String SESSION_COOKIE = "aloft_session";
    private static final SecureRandom RNG = new SecureRandom();
    private static final ThreadLocal<AloftSession> ACTIVE_SESSION = new ThreadLocal<>();

    public static final class AloftSession {
        private final String id;
        private volatile Object userId;
        private volatile String userEmail;
        private volatile String userRole;
        private volatile boolean authenticated;
        private volatile long lastAccessedEpochSec;
        private final ConcurrentHashMap<String, Object> attributes = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, AtomicLong> staticRevisions = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, Object> staticValues = new ConcurrentHashMap<>();
        private final List<Map<String, Object>> pendingStaticUpdates = Collections.synchronizedList(new ArrayList<>());

        AloftSession(String id) {
            this.id = id;
            this.lastAccessedEpochSec = Instant.now().getEpochSecond();
        }

        public String getId() { return id; }
        public Object getUserId() { return userId; }
        public String getUserEmail() { return userEmail; }
        public String getUserRole() { return userRole; }
        public boolean isAuthenticated() { return authenticated; }

        public boolean hasRole(String role) {
            if (!authenticated || role == null || role.isBlank()) return false;
            return role.equalsIgnoreCase(userRole);
        }

        public void touch() {
            this.lastAccessedEpochSec = Instant.now().getEpochSecond();
        }

        public long getLastAccessedEpochSec() {
            return lastAccessedEpochSec;
        }

        public void setAttribute(String key, Object val) {
            if (key == null) return;
            if (val == null) attributes.remove(key);
            else attributes.put(key, val);
        }

        public Object getAttribute(String key) {
            return key == null ? null : attributes.get(key);
        }

        public void authenticate(Object userId, String email, String role, Map<String, Object> initialStatics) {
            this.userId = userId;
            this.userEmail = email;
            this.userRole = role;
            this.authenticated = true;
            if (initialStatics != null && !initialStatics.isEmpty()) {
                this.staticValues.putAll(initialStatics);
            }
        }

        public void clearAuthAndStatics() {
            this.userId = null;
            this.userEmail = null;
            this.userRole = null;
            this.authenticated = false;
            this.attributes.clear();
            this.staticValues.clear();
            this.staticRevisions.clear();
            this.pendingStaticUpdates.clear();
        }

        public long getStaticRevision(String modelName) {
            AtomicLong rev = staticRevisions.get(modelName);
            return rev == null ? 1L : rev.get();
        }

        public Map<String, Long> getAllStaticRevisions(Set<String> modelNames) {
            Map<String, Long> out = new LinkedHashMap<>();
            if (modelNames != null) {
                for (String m : modelNames) {
                    out.put(m, getStaticRevision(m));
                }
            }
            for (Map.Entry<String, AtomicLong> e : staticRevisions.entrySet()) {
                out.put(e.getKey(), e.getValue().get());
            }
            return out;
        }

        public void seedStaticValues(String modelName, Map<String, Object> values) {
            if (modelName != null) {
                staticRevisions.computeIfAbsent(modelName, k -> new AtomicLong(1L));
            }
            if (values != null) {
                for (Map.Entry<String, Object> e : values.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        staticValues.put(e.getKey(), e.getValue());
                    }
                }
            }
        }

        public long recordStaticMutation(String modelName, String fieldName, Object recordId, Object oldVal, Object newVal) {
            long rev = staticRevisions.computeIfAbsent(modelName, k -> new AtomicLong(1L)).incrementAndGet();
            String fqKey = modelName + "." + fieldName;
            if (newVal != null) {
                staticValues.put(fqKey, newVal);
                staticValues.put(fieldName, newVal);
            } else {
                staticValues.remove(fqKey);
                staticValues.remove(fieldName);
            }
            Map<String, Object> evt = new LinkedHashMap<>();
            evt.put("model", modelName);
            evt.put("field", fieldName);
            evt.put("key", fqKey);
            if (recordId != null) evt.put("recordId", recordId);
            if (oldVal != null) evt.put("previous", oldVal);
            evt.put("value", newVal);
            evt.put("version", rev);
            pendingStaticUpdates.add(evt);
            return rev;
        }

        public Map<String, Object> getStaticValues() {
            return Collections.unmodifiableMap(new LinkedHashMap<>(staticValues));
        }

        public List<Map<String, Object>> drainPendingStaticUpdates() {
            synchronized (pendingStaticUpdates) {
                if (pendingStaticUpdates.isEmpty()) return Collections.emptyList();
                List<Map<String, Object>> copy = new ArrayList<>(pendingStaticUpdates);
                pendingStaticUpdates.clear();
                return copy;
            }
        }
    }

    public interface SessionEventListener {
        void onSessionEvent(AloftSession session, String eventType, Map<String, Object> payload);
    }

    public record MiddlewareDecision(boolean allowed, int statusCode, String message, String redirectTo, Map<String, String> responseHeaders) {
        public MiddlewareDecision(boolean allowed, int statusCode, String message, String redirectTo) {
            this(allowed, statusCode, message, redirectTo, Map.of());
        }
        public static MiddlewareDecision allow() { return new MiddlewareDecision(true, 200, null, null, Map.of()); }
        public static MiddlewareDecision allowWithHeaders(Map<String, String> headers) { return new MiddlewareDecision(true, 200, null, null, headers != null ? headers : Map.of()); }
        public static MiddlewareDecision unauthorized(String redirect) { return new MiddlewareDecision(false, 401, "Unauthorized", redirect, Map.of()); }
        public static MiddlewareDecision forbidden(String msg) { return new MiddlewareDecision(false, 403, msg, null, Map.of()); }
        public static MiddlewareDecision deny(int status, String msg) { return new MiddlewareDecision(false, status, msg, null, Map.of()); }
        public static MiddlewareDecision redirect(String target) { return new MiddlewareDecision(false, 302, null, target, Map.of()); }
    }

    private final ConcurrentHashMap<String, AloftSession> sessions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, BiPredicate<AloftSession, AloftHttpRequest>> customMiddleware = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<SessionEventListener> sessionEventListeners = new CopyOnWriteArrayList<>();
    private volatile AloftModuleRegistry moduleRegistry;

    public void addSessionEventListener(SessionEventListener listener) {
        if (listener != null) sessionEventListeners.add(listener);
    }

    public void attachModuleRegistry(AloftModuleRegistry registry) {
        this.moduleRegistry = registry;
    }

    public AloftSession getById(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) return null;
        AloftSession s = sessions.get(sessionId);
        if (s != null) s.touch();
        return s;
    }

    private void emitSessionEvent(AloftSession session, String eventType, Map<String, Object> payload) {
        if (sessionEventListeners.isEmpty() || session == null) return;
        for (SessionEventListener l : sessionEventListeners) {
            try { l.onSessionEvent(session, eventType, payload); } catch (Exception ignored) { }
        }
    }

    public static void setActiveSession(AloftSession session) {
        if (session == null) ACTIVE_SESSION.remove();
        else ACTIVE_SESSION.set(session);
    }

    public static AloftSession getActiveSession() {
        return ACTIVE_SESSION.get();
    }

    public static void clearActiveSession() {
        ACTIVE_SESSION.remove();
    }

    public AloftSession resolveOrCreate(AloftHttpRequest req, AloftHttpResponse res) {
        String existingId = req != null ? req.cookie(SESSION_COOKIE) : null;
        if (existingId != null && !existingId.isBlank()) {
            AloftSession existing = sessions.get(existingId);
            if (existing != null) {
                existing.touch();
                return existing;
            }
        }
        String freshId = generateToken();
        AloftSession created = new AloftSession(freshId);
        sessions.put(freshId, created);
        if (res != null) {
            boolean secure = req != null && req.isSecure();
            res.cookie(SESSION_COOKIE, freshId, 60 * 60 * 24 * 7, true, secure);
        }
        return created;
    }

    public AloftSession getExisting(AloftHttpRequest req) {
        String existingId = req != null ? req.cookie(SESSION_COOKIE) : null;
        if (existingId == null || existingId.isBlank()) return null;
        AloftSession s = sessions.get(existingId);
        if (s != null) s.touch();
        return s;
    }

    public void login(AloftSession session, AloftModelObject userRecord) {
        if (session == null || userRecord == null) return;
        Object id = userRecord.getKey();
        String email = userRecord.getString("email");
        String role = userRecord.getString("role");
        Map<String, Object> statics = userRecord.getModel() != null
                ? userRecord.getModel().extractStaticValues(userRecord)
                : Map.of();
        session.authenticate(id, email, role != null ? role : "member", statics);
        if (userRecord.getModel() != null) {
            session.seedStaticValues(userRecord.getModel().getName(), statics);
        }
    }

    public void login(AloftSession session, Object userId, String email, String role, Map<String, Object> staticVals) {
        if (session == null) return;
        session.authenticate(userId, email, role != null ? role : "member", staticVals);
    }

    public void logout(AloftSession session) {
        if (session == null) return;
        Object prevUserId = session.getUserId();
        String sid = session.getId();
        Map<String, Object> evt = new LinkedHashMap<>();
        evt.put("clearSession", true);
        if (prevUserId != null) evt.put("userId", prevUserId);
        evt.put("sessionId", sid);
        // Notify connected tabs BEFORE clearing userId so all tabs for this user receive clearSession!
        emitSessionEvent(session, "clearSession", evt);
        session.clearAuthAndStatics();
    }

    /**
     * Attaches a session-scoping static change callback to the given model so any
     * {@code ::var} field mutation updates ONLY the matching user's session(s).
     */
    public void attachModel(_AloftModel model) {
        if (model == null || model.getStaticFields().isEmpty()) return;
        model.onStaticChange(event -> propagateStaticChange(event));
    }

    public void propagateStaticChange(_AloftModel.StaticChangeEvent event) {
        if (event == null) return;
        Object targetRecordId = event.recordId();
        AloftSession caller = ACTIVE_SESSION.get();
        List<AloftSession> affected = new ArrayList<>();

        for (AloftSession session : sessions.values()) {
            boolean matchesUser = targetRecordId != null && session.getUserId() != null
                    && String.valueOf(session.getUserId()).equals(String.valueOf(targetRecordId));
            boolean isCallerWithoutUserId = (targetRecordId == null && caller == session)
                    || (caller == session && session.getUserId() == null);
            boolean isBulkChange = targetRecordId == null && caller == null;

            if (matchesUser || isCallerWithoutUserId || isBulkChange) {
                long rev = session.recordStaticMutation(
                        event.modelName(), event.fieldName(), targetRecordId, event.oldValue(), event.newValue());
                affected.add(session);
                notifyStaticPush(session, event, rev);
            }
        }
        // Also ensure caller session is always updated if authenticated user updated their own record or an anonymous dev session ran the update
        if (affected.isEmpty() && caller != null && (targetRecordId == null || caller.getUserId() == null
                || Objects.equals(String.valueOf(caller.getUserId()), String.valueOf(targetRecordId)))) {
            long rev = caller.recordStaticMutation(
                    event.modelName(), event.fieldName(), targetRecordId, event.oldValue(), event.newValue());
            notifyStaticPush(caller, event, rev);
        }
    }

    private void notifyStaticPush(AloftSession session, _AloftModel.StaticChangeEvent event, long rev) {
        if (sessionEventListeners.isEmpty()) return;
        Map<String, Object> change = new LinkedHashMap<>();
        change.put("model", event.modelName());
        change.put("field", event.fieldName());
        change.put("key", event.modelName() + "." + event.fieldName());
        if (event.recordId() != null) change.put("recordId", event.recordId());
        if (event.oldValue() != null) change.put("previous", event.oldValue());
        change.put("value", event.newValue());
        change.put("version", rev);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("staticUpdated", List.of(change));
        payload.put("staticState", session.getStaticValues());
        payload.put("staticVersions", Map.of(event.modelName(), rev));
        emitSessionEvent(session, "staticUpdate", payload);
    }

    /**
     * Builds the per-session static sync payload for {@code POST /state}.
     * Only sessions whose per-session static revision advanced ahead of the client's
     * {@code staticVersions} receive refreshed {@code staticState} and {@code staticUpdated}.
     */
    public Map<String, Object> buildSessionStaticSync(AloftSession session,
                                                      Map<String, _AloftModel> models,
                                                      Map<String, Object> clientVersions) {
        Map<String, Object> sync = new LinkedHashMap<>();
        Set<String> staticModelNames = new java.util.LinkedHashSet<>();
        if (models != null) {
            for (Map.Entry<String, _AloftModel> e : models.entrySet()) {
                if (!e.getValue().getStaticFields().isEmpty()) staticModelNames.add(e.getKey());
            }
        }
        if (staticModelNames.isEmpty()) {
            sync.put("staticCacheHit", true);
            return sync;
        }

        Map<String, Long> effectiveVersions = session != null
                ? session.getAllStaticRevisions(staticModelNames)
                : new LinkedHashMap<>();
        if (effectiveVersions.isEmpty() && models != null) {
            for (String m : staticModelNames) effectiveVersions.put(m, models.get(m).getStaticRevision());
        }
        sync.put("staticVersions", effectiveVersions);

        boolean allMatch = true;
        Map<String, Object> refreshed = new LinkedHashMap<>();
        for (String modelName : staticModelNames) {
            long sRev = effectiveVersions.getOrDefault(modelName, 1L);
            long cRev = -1L;
            if (clientVersions != null && clientVersions.get(modelName) instanceof Number n) {
                cRev = n.longValue();
            }
            if (cRev >= 0 && cRev < sRev) {
                allMatch = false;
                if (session != null && !session.getStaticValues().isEmpty()) {
                    refreshed.putAll(session.getStaticValues());
                } else if (models != null && models.containsKey(modelName)) {
                    refreshed.putAll(models.get(modelName).getLastStaticValues());
                }
            }
        }
        List<Map<String, Object>> pending = session != null ? session.drainPendingStaticUpdates() : List.of();
        if (!pending.isEmpty()) {
            allMatch = false;
            sync.put("staticUpdated", pending);
            if (session != null) refreshed.putAll(session.getStaticValues());
        }
        sync.put("staticCacheHit", allMatch);
        if (!refreshed.isEmpty()) {
            sync.put("staticState", refreshed);
        }
        return sync;
    }

    public void registerMiddleware(String name, BiPredicate<AloftSession, AloftHttpRequest> predicate) {
        if (name != null && !name.isBlank() && predicate != null) {
            customMiddleware.put(name.trim().toLowerCase(Locale.ROOT), predicate);
        }
    }

    public MiddlewareDecision checkMiddleware(List<String> middlewareNames, AloftSession session, AloftHttpRequest req) {
        Map<String, String> collectedHeaders = new LinkedHashMap<>();

        // 1. Run global module middleware first
        AloftModuleRegistry reg = this.moduleRegistry;
        if (reg != null && !reg.getGlobalMiddleware().isEmpty()) {
            AloftModuleMiddleware.RequestContext mctx = toModuleRequestContext(session, req);
            for (AloftModuleMiddleware gmw : reg.getGlobalMiddleware()) {
                AloftModuleMiddleware.Outcome outcome = gmw.handle(mctx);
                if (outcome == null) continue;
                collectedHeaders.putAll(outcome.getResponseHeaders());
                if (!outcome.isAllowed()) {
                    return toDecision(outcome);
                }
            }
        }

        if (middlewareNames == null || middlewareNames.isEmpty()) {
            return collectedHeaders.isEmpty() ? MiddlewareDecision.allow() : MiddlewareDecision.allowWithHeaders(collectedHeaders);
        }
        for (String raw : middlewareNames) {
            if (raw == null || raw.isBlank()) continue;
            String mw = raw.trim().toLowerCase(Locale.ROOT);
            if ("auth".equals(mw) || "authenticated".equals(mw)) {
                if (session == null || !session.isAuthenticated()) {
                    return MiddlewareDecision.unauthorized("/login");
                }
            } else if ("guest".equals(mw)) {
                if (session != null && session.isAuthenticated()) {
                    return MiddlewareDecision.redirect("/");
                }
            } else if ("admin".equals(mw)) {
                if (session == null || !session.isAuthenticated()) {
                    return MiddlewareDecision.unauthorized("/login");
                }
                if (!session.hasRole("admin")) {
                    return MiddlewareDecision.forbidden("Admin role required");
                }
            } else if (mw.startsWith("role:")) {
                String needed = mw.substring(5).trim();
                if (session == null || !session.isAuthenticated()) {
                    return MiddlewareDecision.unauthorized("/login");
                }
                if (!session.hasRole(needed)) {
                    return MiddlewareDecision.forbidden("Role '" + needed + "' required");
                }
            } else if (customMiddleware.containsKey(mw)) {
                if (!customMiddleware.get(mw).test(session, req)) {
                    return MiddlewareDecision.forbidden("Blocked by middleware '" + raw + "'");
                }
            } else if (reg != null) {
                var modMw = reg.findMiddleware(raw.trim()).or(() -> reg.findMiddleware(mw));
                if (modMw.isPresent()) {
                    AloftModuleMiddleware.Outcome outcome = modMw.get().handle(toModuleRequestContext(session, req));
                    if (outcome != null) {
                        collectedHeaders.putAll(outcome.getResponseHeaders());
                        if (!outcome.isAllowed()) {
                            return toDecision(outcome);
                        }
                    }
                }
            }
        }
        return collectedHeaders.isEmpty() ? MiddlewareDecision.allow() : MiddlewareDecision.allowWithHeaders(collectedHeaders);
    }

    private static AloftModuleMiddleware.RequestContext toModuleRequestContext(AloftSession session, AloftHttpRequest req) {
        Map<String, String> hdrs = new LinkedHashMap<>();
        if (req != null && req.headers() != null) {
            for (var field : req.headers()) {
                hdrs.put(field.getName(), field.getValue());
            }
        }
        return new AloftModuleMiddleware.RequestContext(
                req != null ? req.method() : "GET",
                req != null ? req.path() : "/",
                session != null ? session.getId() : null,
                session != null && session.getUserId() != null ? String.valueOf(session.getUserId()) : null,
                session != null ? session.getUserRole() : null,
                session != null && session.isAuthenticated(),
                req != null && req.path() != null && req.path().startsWith("/state"),
                hdrs,
                req != null ? req.queryParams() : Map.of()
        );
    }

    private static MiddlewareDecision toDecision(AloftModuleMiddleware.Outcome outcome) {
        if (outcome.getRedirectLocation() != null && !outcome.getRedirectLocation().isBlank()) {
            return MiddlewareDecision.redirect(outcome.getRedirectLocation());
        }
        return MiddlewareDecision.deny(outcome.getStatusCode(), outcome.getErrorMessage());
    }

    private static String generateToken() {
        byte[] bytes = new byte[32];
        RNG.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
