package cl.nexbyte.sigera;

/** Reglas de cierre independientes de HTTP y de la persistencia. */
public final class Rules {
    private Rules() { }
    public static String closure(String level, boolean owner, boolean head, boolean ownSubstitution,
                                 String state, int pendingTasks, boolean pendingFlow) {
        return closure(level, owner, head, ownSubstitution, false, state, pendingTasks, pendingFlow);
    }
    public static String closure(String level, boolean owner, boolean head, boolean ownSubstitution, boolean selfClosureAuthorized,
                                 String state, int pendingTasks, boolean pendingFlow) {
        closeGuards(owner, ownSubstitution && !selfClosureAuthorized, state, pendingTasks, pendingFlow);
        if (head && owner) return ownSubstitution && selfClosureAuthorized ? "SUBROGANCIA_AUTORIZADA" : "JEFATURA_PROPIA";
        if (owner && "BAJA".equals(level)) return "PROFESIONAL_BAJA";
        if (head && "EN_REVISION".equals(state)) return "JEFATURA";
        throw new Problem(403, "El responsable solicita término; la jefatura confirma, salvo BAJA o jefatura propia.");
    }
    static void closeErroneous(boolean owner, boolean head, boolean ownSubstitution, String state,
                               int pendingTasks, boolean pendingFlow) {
        closeErroneous(owner, head, ownSubstitution, false, state, pendingTasks, pendingFlow);
    }
    static void closeErroneous(boolean owner, boolean head, boolean ownSubstitution, boolean selfClosureAuthorized, String state,
                               int pendingTasks, boolean pendingFlow) {
        if (!head) Problem.denied();
        closeGuards(owner, ownSubstitution && !selfClosureAuthorized, state, pendingTasks, pendingFlow);
    }
    private static void closeGuards(boolean owner, boolean ownSubstitution, String state, int pendingTasks, boolean pendingFlow) {
        Problem.require(!"CERRADO".equals(state), "El Caso ya está cerrado.");
        Problem.require(pendingTasks == 0, "Hay tareas pendientes. Complétalas o cancélalas con fundamento antes de cerrar.");
        Problem.require(!pendingFlow, "Hay decisiones de continuidad pendientes.");
        Problem.require(!(owner && ownSubstitution), "El subrogante no confirma su propio Caso: requiere revisión titular.");
    }
    static void requireActuation(boolean hasActuation) {
        Problem.require(hasActuation,"Registra una actuación vigente de este Caso antes del cierre ordinario.");
    }
    /**
     * Solicitar termino es una facultad distinta de confirmar el cierre: la ejerce solo el responsable,
     * en cualquier nivel de complejidad (incluido el subrogante en su propio Caso), y la jefatura decide.
     */
    public static void closeRequest(boolean owner, String state, int pendingTasks, boolean pendingFlow) {
        if (!owner) Problem.denied();
        Problem.require(!"CERRADO".equals(state), "El Caso está cerrado.");
        Problem.require(!"EN_REVISION".equals(state), "Ya está en revisión.");
        Problem.require(!pendingFlow, "Hay una derivación pendiente.");
        Problem.require(pendingTasks == 0, "Completa o cancela las tareas pendientes antes de solicitar el cierre.");
    }
    public static void requirementClosable(int openCases, int pendingDecisions, boolean principalHead) {
        if (!principalHead) Problem.denied();
        Problem.require(openCases == 0, "Todavía existen Casos abiertos.");
        Problem.require(pendingDecisions == 0, "Hay decisiones pendientes de continuidad.");
    }
    public static void derivable(boolean open, int pendingTasks) {
        Problem.require(open, "El Caso de origen no está en gestión.");
        Problem.require(pendingTasks == 0, "Resuelve las tareas pendientes antes de aceptar la derivación.");
    }
}
