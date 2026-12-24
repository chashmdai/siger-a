package cl.nexbyte.sigera;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Catalogo institucional y composicion de los 51 avisos internos por correo (1.0.3, D111; precisa D46 y D97).
 * Separa el contenido editorial y el armado del mensaje respecto de la cola durable ({@link MailOutbox}) y de las
 * primitivas HTML ({@link MailHtml}). Los textos almacenados en inbox_notice no cambian: siguen siendo la clave
 * cerrada de este catalogo y la marca "ya avisado" de D24.
 */
final class NoticeMail {
    private NoticeMail(){}

    static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm").withZone(ExternalProjection.ZONE);
    static final String NO_LINK_HINT="Ingresa a SIGER desde la red institucional y abre Notificaciones.";
    static final String NO_REPLY="No respondas a este correo: el buzón de envío no recibe respuestas.";

    /** Entrada editorial cerrada por texto de aviso interno. */
    record Entry(String subject,String title,String summary,String action,String buttonLabel,String reason,boolean highPriority){}

    /** Contexto estrictamente organizacional o propio del destinatario (D111); sin datos de personas ni texto libre. */
    record Context(String kind,String folio,String scopeName,String flowKind,String originScopeName,String targetScopeName,
                   Long subFromMs,Long subUntilMs,Boolean subIndefinite,Long noticeAtMs){}

    /** Resultado listo para el transporte Graph. */
    record Composed(String subject,String preheader,String html){}

    private static final Entry GENERIC=new Entry(
        null,
        "Notificación de SIGER",
        "Tienes una notificación registrada en SIGER que requiere tu revisión.",
        "Ingresa a SIGER y abre Notificaciones para consultarla.",
        "Abrir en SIGER",
        "Recibes este aviso porque SIGER registró una notificación dirigida a tu cuenta.",
        false
    );

    private static final Map<String,String> KIND_LABELS=Map.of(
        "COM","Comunicación",
        "SOL","Solicitud",
        "REQ","Requerimiento",
        "CAS","Caso",
        "FLUJO","Petición entre unidades",
        "SUBROGANCIA","Subrogancia",
        "AMBITO","Ámbito institucional"
    );

    private static final Map<String,String> FLOW_LABELS=Map.of(
        "COLABORACION","Colaboración",
        "TRANSFERENCIA","Transferencia",
        "DERIVACION","Derivación"
    );

    static final Map<String,Entry> CATALOG;
    static{
        var m=new LinkedHashMap<String,Entry>();
        // --- Comunicaciones y Distribucion (5) ----------------------------------------------------------------------
        put(m,"Hay un ingreso pendiente de clasificacion.",
            "Ingreso por distribuir",
            "Nueva Comunicación pendiente de distribución",
            "Se registró una Comunicación en SIGER que está pendiente de clasificación y distribución hacia la unidad o sede competente.",
            "Abre la Comunicación en la bandeja Comunicaciones para distribuirla, vincularla a un Requerimiento existente o desestimarla si corresponde.",
            "Abrir Comunicación",
            "Recibes este aviso porque tienes habilitada la función de Distribución para este ingreso.",
            false);
        put(m,DistributionNotices.TEXT,
            "Ingreso del Formulario por distribuir",
            "Ingreso del Formulario Público pendiente de distribución",
            "Llegó una nueva Comunicación desde el Formulario Público. Más abajo encontrarás el contenido completo para su revisión y distribución.",
            "Revisa los antecedentes y abre la Comunicación en SIGER para distribuirla, vincularla a un Requerimiento o desestimarla.",
            "Abrir Comunicación",
            "Recibes este aviso porque tienes habilitada la función de Distribución para los ingresos del Formulario Público en este territorio.",
            false);
        put(m,DistributionNotices.RISK_TEXT,
            "Ingreso del Formulario con riesgo inminente por distribuir",
            "Ingreso del Formulario Público con NNA en riesgo inminente",
            "Llegó una Comunicación desde el Formulario Público en la que se informa un NNA en riesgo inminente. Más abajo figura el contenido completo para agilizar su distribución.",
            "Revisa de inmediato los antecedentes y abre la Comunicación en SIGER para distribuirla con prioridad a la unidad o sede competente.",
            "Abrir Comunicación",
            "Recibes este aviso porque tienes habilitada la función de Distribución para los ingresos del Formulario Público en este territorio.",
            true);
        put(m,"Una SOL fue devuelta a clasificacion.",
            "SOL devuelta a clasificación",
            "Solicitud devuelta a Distribución",
            "Una jefatura receptora devolvió una Solicitud para que sea reclasificada y redistribuida.",
            "Abre la Comunicación en la bandeja Comunicaciones para revisar el motivo de devolución y redistribuirla o desestimarla.",
            "Abrir Comunicación",
            "Recibes este aviso porque tienes habilitada la función de Distribución para esta Comunicación.",
            false);
        put(m,"Una COM rechazada como antecedente requiere nueva clasificacion.",
            "Antecedente rechazado: COM por clasificar",
            "Comunicación rechazada como antecedente",
            "La propuesta de vincular esta Comunicación como antecedente de un Requerimiento fue rechazada y devuelta a clasificación.",
            "Abre la Comunicación en la bandeja Comunicaciones para revisar el rechazo y definir su nuevo destino.",
            "Abrir Comunicación",
            "Recibes este aviso porque tienes habilitada la función de Distribución para esta Comunicación.",
            false);

        // --- Solicitudes (2) ----------------------------------------------------------------------------------------
        put(m,"Tienes una SOL pendiente de asumir.",
            "SOL pendiente de asumir",
            "Nueva Solicitud pendiente de asumir",
            "Distribución remitió una Solicitud a tu ámbito institucional para su revisión y decisión.",
            "Abre la Solicitud en la bandeja Solicitudes para asumirla, redirigirla a otro ámbito, devolverla a Distribución o desestimarla.",
            "Revisar Solicitud",
            "Recibes este aviso porque eres autoridad receptora de Solicitudes en el ámbito de destino.",
            false);
        put(m,"Una SOL fue remitida a tu ambito.",
            "SOL remitida a tu ámbito",
            "Solicitud redirigida a tu ámbito",
            "Una Solicitud fue remitida o redistribuida hacia tu ámbito institucional y quedó pendiente de decisión.",
            "Abre la Solicitud en la bandeja Solicitudes para asumirla, redirigirla, devolverla a Distribución o desestimarla.",
            "Revisar Solicitud",
            "Recibes este aviso porque eres autoridad receptora de Solicitudes en el ámbito de destino.",
            false);

        // --- Atencion directa y entregas (9) ------------------------------------------------------------------------
        put(m,"Una primera atencion requiere un Caso de seguimiento.",
            "Primera atención con seguimiento",
            "Atención directa registrada con requerimiento de seguimiento",
            "Se registró una Atención directa indicando que necesita seguimiento mediante la apertura de un Caso.",
            "Abre el Requerimiento en la bandeja Requerimientos (filtro Seguimiento por asignar) para evaluar los antecedentes y abrir el Caso correspondiente.",
            "Abrir Requerimiento",
            "Recibes este aviso porque ejerces la jefatura principal del Requerimiento.",
            false);
        put(m,"Una primera atencion necesita asignacion de Caso.",
            "Primera atención sin Caso asignado",
            "Atención directa actualizada: requiere apertura de Caso",
            "La ficha de Atención directa fue actualizada e indica ahora que el Requerimiento necesita seguimiento mediante un Caso.",
            "Abre el Requerimiento en la bandeja Requerimientos para revisar la ficha y abrir el Caso correspondiente.",
            "Abrir Requerimiento",
            "Recibes este aviso porque ejerces la jefatura principal del Requerimiento.",
            false);
        put(m,"Tienes una primera atencion para recibir y continuar.",
            "Primera atención por recibir",
            "Entrega de Atención directa por recibir",
            "Se te envió una Atención directa para que la recibas y continúes su gestión en SIGER.",
            "Abre el Requerimiento en la bandeja Requerimientos (filtro Por recibir) para recibir la entrega o devolverla con observaciones.",
            "Abrir Requerimiento",
            "Recibes este aviso porque fuiste indicado(a) directamente como destinatario(a) de esta entrega.",
            false);
        put(m,"Tienes una primera atencion para recibir.",
            "Primera atención por recibir",
            "Entrega de Atención directa dirigida a tu ámbito",
            "Se remitió una Atención directa a tu ámbito institucional para su recepción y continuidad.",
            "Abre el Requerimiento en la bandeja Requerimientos (filtro Por recibir) para recibir la entrega o devolverla.",
            "Abrir Requerimiento",
            "Recibes este aviso porque eres autoridad receptora del ámbito al que fue dirigida la entrega.",
            false);
        put(m,"Tu entrega de primera atencion fue recibida.",
            "Entrega de primera atención decidida",
            "Tu entrega de Atención directa fue recibida",
            "El destinatario aceptó la entrega de Atención directa que enviaste y asumió la continuidad de la ficha.",
            "Abre el Requerimiento en la bandeja Requerimientos si necesitas consultar el registro de la recepción.",
            "Abrir Requerimiento",
            "Recibes este aviso porque fuiste quien envió la entrega de esta Atención directa.",
            false);
        put(m,"Tu entrega de primera atencion fue devuelta.",
            "Entrega de primera atención decidida",
            "Tu entrega de Atención directa fue devuelta",
            "El destinatario devolvió la entrega de Atención directa que enviaste, por lo que el encargo permanece bajo tu responsabilidad.",
            "Abre el Requerimiento en la bandeja Requerimientos para revisar el motivo de la devolución y definir el siguiente paso.",
            "Abrir Requerimiento",
            "Recibes este aviso porque fuiste quien envió la entrega de esta Atención directa.",
            false);
        put(m,"Tu entrega de primera atencion fue retirada.",
            "Entrega de primera atención decidida",
            "Tu entrega de Atención directa fue retirada",
            "La entrega pendiente de Atención directa quedó retirada antes de ser recibida por su destinatario.",
            "Abre el Requerimiento en la bandeja Requerimientos para verificar el estado vigente de la atención.",
            "Abrir Requerimiento",
            "Recibes este aviso porque fuiste quien envió la entrega de esta Atención directa.",
            false);
        put(m,"Se registro continuidad de primera atencion; el principal del REQ no cambia.",
            "Continuidad de primera atención",
            "Continuidad registrada en Atención directa",
            "Se concretó la recepción de una entrega de Atención directa. La jefatura principal del Requerimiento se mantiene sin cambios.",
            "Abre el Requerimiento en la bandeja Requerimientos si necesitas supervisar su avance o abrir un Caso.",
            "Abrir Requerimiento",
            "Recibes este aviso porque ejerces la jefatura principal del Requerimiento.",
            false);
        put(m,Attention.NEW_NOTICE,
            "Primera atención registrada",
            "Nueva Atención directa registrada",
            "Se registró una Atención directa en tu ámbito. Como jefatura principal, te corresponde decidir si se abre un Caso o si se cierra el Requerimiento.",
            "Abre el Requerimiento en la bandeja Requerimientos para revisar la ficha y definir su curso de acción o cierre.",
            "Abrir Requerimiento",
            "Recibes este aviso porque ejerces la jefatura principal del Requerimiento.",
            false);

        // --- Requerimientos (6 + 2 de reasignacion) -----------------------------------------------------------------
        put(m,"Se asigno un REQ por asuncion directa de jefatura.",
            "REQ asignado por asunción directa",
            "Requerimiento asignado por asunción directa",
            "Tu jefatura asumió directamente una Comunicación y te asignó la atención del Requerimiento resultante.",
            "Abre el Requerimiento en la bandeja Requerimientos para revisar los antecedentes y registrar las gestiones iniciales.",
            "Abrir Requerimiento",
            "Recibes este aviso porque fuiste designado(a) para atender este Requerimiento.",
            false);
        put(m,"Se te asigno la atencion de un REQ; si requiere seguimiento debe abrirse un Caso.",
            "REQ asignado",
            "Atención de Requerimiento asignada",
            "Al asumir una Solicitud, se te asignó la atención directa de este Requerimiento. Si necesita seguimiento formal, la jefatura deberá abrir un Caso.",
            "Abre el Requerimiento en la bandeja Requerimientos para revisar los antecedentes y registrar las actuaciones correspondientes.",
            "Abrir Requerimiento",
            "Recibes este aviso porque fuiste designado(a) como encargado(a) de la atención de este Requerimiento.",
            false);
        put(m,"Una COM fue propuesta como antecedente de tu REQ.",
            "Antecedente propuesto para tu REQ",
            "Comunicación propuesta como antecedente",
            "Se propuso vincular una Comunicación como antecedente de este Requerimiento y quedó pendiente de evaluación.",
            "Abre el Requerimiento en la bandeja Requerimientos para admitir el antecedente (y habilitarlo en un Caso si corresponde) o rechazarlo.",
            "Abrir Requerimiento",
            "Recibes este aviso porque ejerces la jefatura principal del Requerimiento.",
            false);
        put(m,"Un REQ fue cerrado expresamente por su jefatura principal.",
            "REQ cerrado",
            "Requerimiento cerrado",
            "La jefatura principal registró el cierre expreso de este Requerimiento.",
            "Abre el Requerimiento en la bandeja Requerimientos si necesitas consultar el cierre registrado.",
            "Abrir Requerimiento",
            "Recibes este aviso porque registraste o constituiste originalmente este Requerimiento.",
            false);
        put(m,"Cambio el estado de un Caso del REQ.",
            "Cambio de estado de un Caso del REQ",
            "Un Caso del Requerimiento fue cerrado",
            "Cambió el estado de un Caso asociado a este Requerimiento tras registrarse su cierre. Recuerda que el cierre del Requerimiento es una decisión separada.",
            "Abre el Requerimiento en la bandeja Requerimientos para revisar sus Casos y evaluar si corresponde cerrarlo o abrir nuevas gestiones.",
            "Abrir Requerimiento",
            "Recibes este aviso porque ejerces la jefatura principal del Requerimiento.",
            false);
        put(m,"Hay una solicitud de reapertura.",
            "Solicitud de reapertura",
            "Nueva solicitud de reapertura",
            "Se registró una solicitud de reapertura o nueva gestión asociada a este Requerimiento y está pendiente de resolución.",
            "Abre el Requerimiento en la bandeja Requerimientos para revisar el fundamento y aceptar o rechazar la solicitud.",
            "Abrir Requerimiento",
            "Recibes este aviso porque ejerces la jefatura del ámbito que debe resolver la reapertura.",
            false);

        // --- Casos, tareas y antecedentes (15) ----------------------------------------------------------------------
        put(m,"Cambio tu asignacion; se conserva tu autoria historica.",
            "Cambio de asignación",
            "Cambio de responsabilidad en un Caso",
            "La jefatura reasignó este Caso y sus tareas pendientes a otro profesional. Tu autoría histórica en las actuaciones se conserva.",
            "Revisa tu bandeja Casos para confirmar tu cartera vigente.",
            "Abrir Caso",
            "Recibes este aviso porque eras el o la profesional responsable de este Caso.",
            false);
        put(m,"Fuiste incorporado al equipo de un Caso.",
            "Incorporación al equipo de un Caso",
            "Te incorporaron al equipo de un Caso",
            "Fuiste agregado(a) como integrante de apoyo en el equipo de este Caso para colaborar en su gestión.",
            "Abre el Caso en la bandeja Casos para conocer los antecedentes y coordinar las gestiones con el responsable.",
            "Abrir Caso",
            "Recibes este aviso porque fuiste incorporado(a) al equipo de este Caso.",
            false);
        put(m,"Un Caso requiere revision de termino.",
            "Caso en revisión de término",
            "Caso enviado a revisión de término",
            "El profesional responsable solicitó el cierre de este Caso y quedó pendiente tu revisión como jefatura.",
            "Abre el Caso en la bandeja Casos para revisar las actuaciones y confirmar el cierre o devolverlo con observaciones.",
            "Abrir Caso",
            "Recibes este aviso porque ejerces la jefatura del ámbito a cargo de este Caso.",
            false);
        put(m,"El responsable retiro su solicitud de cierre; el Caso vuelve a gestion.",
            "Solicitud de cierre retirada",
            "Solicitud de cierre de Caso retirada",
            "El profesional responsable retiró la solicitud de término que había enviado, por lo que el Caso volvió a gestión.",
            "Abre el Caso en la bandeja Casos si necesitas revisar el motivo del retiro.",
            "Abrir Caso",
            "Recibes este aviso porque ejerces la jefatura del ámbito a cargo de este Caso.",
            false);
        put(m,"La jefatura devolvio el termino con observaciones.",
            "Término devuelto con observaciones",
            "Solicitud de cierre devuelta con observaciones",
            "Tu jefatura devolvió la solicitud de término de este Caso con observaciones, por lo que volvió a estado en gestión.",
            "Abre el Caso en la bandeja Casos para revisar las observaciones registradas y realizar las gestiones indicadas.",
            "Abrir Caso",
            "Recibes este aviso porque eres el o la profesional responsable de este Caso.",
            false);
        put(m,"Tienes una tarea asignada en un Caso.",
            "Tarea asignada",
            "Nueva tarea asignada en un Caso",
            "Se creó una tarea a tu cargo dentro de este Caso y ya figura en tu agenda de pendientes.",
            "Abre el Caso o revisa la bandeja Tareas para ver los detalles, plazos y registrar su avance o cumplimiento.",
            "Abrir Caso",
            "Recibes este aviso porque fuiste designado(a) como ejecutor(a) de esta tarea.",
            false);
        put(m,"Una tarea fue actualizada o reasignada.",
            "Tarea actualizada",
            "Tarea actualizada o reasignada",
            "Se modificaron las condiciones, el plazo o el ejecutor de una tarea que actualmente está asignada a tu cuenta.",
            "Abre el Caso o revisa la bandeja Tareas para verificar la programación vigente de la tarea.",
            "Abrir Caso",
            "Recibes este aviso porque eres el o la ejecutor(a) vigente de esta tarea.",
            false);
        put(m,"Recordatorio: tienes una tarea pendiente de este Caso. Revisa tu agenda.",
            "Recordatorio de tarea",
            "Recordatorio de tarea pendiente",
            "Tienes una tarea pendiente o en curso en este Caso cuyo recordatorio programado ha llegado.",
            "Abre el Caso o ingresa a la bandeja Tareas para revisar el compromiso pendiente y registrar su avance o cumplimiento.",
            "Abrir Caso",
            "Recibes este aviso porque eres el o la ejecutor(a) de una tarea pendiente con recordatorio activo.",
            false);
        put(m,"Tienes una asignacion de Caso. El acuse es independiente de la responsabilidad.",
            "Caso asignado",
            "Nuevo Caso asignado a tu cargo",
            "Se te asignó la responsabilidad de este Caso. El acuse de recibo es independiente de la responsabilidad vigente.",
            "Abre el Caso en la bandeja Casos para revisar los antecedentes, acusar recibo de la asignación e iniciar la gestión.",
            "Abrir Caso",
            "Recibes este aviso porque fuiste asignado(a) como profesional responsable de este Caso.",
            false);
        put(m,"El Caso fue cerrado. El cierre del REQ es una decision separada.",
            "Caso cerrado",
            "El Caso fue cerrado",
            "Se registró el cierre definitivo de este Caso. El cierre del Requerimiento asociado es una decisión separada de su jefatura principal.",
            "Abre el Caso en la bandeja Casos si necesitas consultar la constancia de cierre.",
            "Abrir Caso",
            "Recibes este aviso porque eras el o la profesional responsable de este Caso.",
            false);
        put(m,"Un antecedente fue habilitado para tu Caso; no implica reapertura.",
            "Antecedente habilitado para tu Caso",
            "Nuevo antecedente habilitado en tu Caso",
            "La jefatura principal admitió una Comunicación vinculada y la habilitó como antecedente en este Caso. Esta habilitación no implica reapertura.",
            "Abre el Caso en la bandeja Casos para revisar el antecedente habilitado.",
            "Abrir Caso",
            "Recibes este aviso porque eres el o la profesional responsable de este Caso.",
            false);
        put(m,Invitations.RECEIVED_NOTICE,
            "Antecedentes recibidos",
            "Antecedentes complementarios recibidos",
            "Se recibieron en SIGER los antecedentes complementarios solicitados al requirente para este Caso.",
            "Abre el Caso en la bandeja Casos para revisar los antecedentes recibidos y sus adjuntos disponibles.",
            "Abrir Caso",
            "Recibes este aviso porque eres responsable del Caso o solicitaste estos antecedentes complementarios.",
            false);
        put(m,"No se pudo publicar una solicitud de antecedentes; puedes solicitarla nuevamente.",
            "Solicitud de antecedentes no publicada",
            "Solicitud de antecedentes no publicada",
            "No fue posible publicar en el Formulario Público la solicitud de antecedentes complementarios que generaste para este Caso.",
            "Abre el Caso en la bandeja Casos para verificar el estado de la solicitud y emitir una nueva si corresponde.",
            "Abrir Caso",
            "Recibes este aviso porque creaste esta solicitud de antecedentes complementarios.",
            false);
        put(m,CitizenMail.UNSENT_NOTICE,
            "Correo de antecedentes sin enviar",
            "Correo de la solicitud de antecedentes sin enviar o sin confirmar",
            "No fue posible enviar al requirente, o confirmar que salió, el correo con el enlace de la solicitud de antecedentes complementarios de este Caso. La solicitud sigue activa y ese correo no se volverá a enviar.",
            "Abre el Caso en la bandeja Casos y revisa el estado del correo. Para enviarlo otra vez, revoca la solicitud y emite una nueva.",
            "Abrir Caso",
            "Recibes este aviso porque creaste esta solicitud de antecedentes complementarios o eres responsable del Caso.",
            false);
        put(m,CitizenMail.EXPIRED_NOTICE,
            "Solicitud de antecedentes vencida sin envío",
            "Solicitud de antecedentes vencida sin constancia de envío",
            "Terminó el plazo de una solicitud de antecedentes complementarios de este Caso y no consta que el correo con el enlace haya salido. Es posible que el requirente nunca la haya recibido.",
            "Abre el Caso en la bandeja Casos. Si los antecedentes aún se necesitan, emite una nueva solicitud; si vuelve a ocurrir, informa a TI.",
            "Abrir Caso",
            "Recibes este aviso porque creaste esta solicitud de antecedentes complementarios o eres responsable del Caso.",
            false);

        // --- Peticiones entre unidades (6) --------------------------------------------------------------------------
        put(m,"Tienes una peticion de colaboracion.",
            "Petición de colaboración",
            "Nueva petición de colaboración",
            "Otra unidad o sede solicitó la colaboración de tu ámbito para abrir un Caso paralelo bajo el mismo Requerimiento.",
            "Abre la petición en la bandeja Peticiones entre unidades para aceptar y asignar un responsable o rechazarla con fundamento.",
            "Revisar petición",
            "Recibes este aviso porque ejerces la jefatura del ámbito destinatario de esta petición.",
            false);
        put(m,"Se resolvio una peticion de colaboracion.",
            "Petición de colaboración resuelta",
            "Petición de colaboración resuelta",
            "Se registró una decisión sobre la petición de colaboración que solicitó tu ámbito.",
            "Abre la petición en la bandeja Peticiones entre unidades para conocer el resultado y el fundamento registrado.",
            "Revisar petición",
            "Recibes este aviso porque ejerces la jefatura del ámbito que originó esta petición.",
            false);
        put(m,"Tienes una peticion de transferencia.",
            "Petición de transferencia",
            "Nueva petición de transferencia de Requerimiento",
            "Otra unidad o sede solicitó transferir la jefatura principal de este Requerimiento hacia tu ámbito institucional.",
            "Abre la petición en la bandeja Peticiones entre unidades para aceptar la transferencia o rechazarla con fundamento.",
            "Revisar petición",
            "Recibes este aviso porque ejerces la jefatura del ámbito destinatario de esta petición.",
            false);
        put(m,"Se resolvio una peticion de transferencia.",
            "Petición de transferencia resuelta",
            "Petición de transferencia resuelta",
            "Se registró una decisión sobre la petición de transferencia del Requerimiento enviada desde tu ámbito.",
            "Abre la petición en la bandeja Peticiones entre unidades para revisar el resultado y verificar la jefatura principal vigente.",
            "Revisar petición",
            "Recibes este aviso porque ejerces la jefatura del ámbito que originó esta petición.",
            false);
        put(m,"Tienes una peticion de derivacion.",
            "Petición de derivación",
            "Nueva petición de derivación de Caso",
            "Otra unidad o sede solicitó derivar un Caso a tu ámbito. Si la aceptas, se abrirá el Caso sucesor y se cerrará el de origen en el mismo acto.",
            "Abre la petición en la bandeja Peticiones entre unidades para aceptarla y asignar responsable o rechazarla con fundamento.",
            "Revisar petición",
            "Recibes este aviso porque ejerces la jefatura del ámbito destinatario de esta petición.",
            false);
        put(m,"Se resolvio una peticion de derivacion.",
            "Petición de derivación resuelta",
            "Petición de derivación resuelta",
            "Se registró una decisión sobre la petición de derivación de Caso enviada desde tu ámbito.",
            "Abre la petición en la bandeja Peticiones entre unidades para conocer el resultado y el estado del Caso.",
            "Revisar petición",
            "Recibes este aviso porque ejerces la jefatura del ámbito que originó esta petición.",
            false);

        // --- Subrogancias (4) ---------------------------------------------------------------------------------------
        put(m,"TI registro tu subrogancia durante el periodo indicado en el acto institucional.",
            "Subrogancia registrada",
            "Subrogancia registrada a tu nombre",
            "TI registró tu subrogancia para el ámbito institucional y la vigencia indicados en el acto correspondiente.",
            "Ingresa a SIGER y abre Notificaciones para confirmar la vigencia y revisar las bandejas del ámbito subrogado.",
            "Ver Notificaciones",
            "Recibes este aviso porque fuiste registrado(a) como subrogante en este acto.",
            false);
        put(m,"TI actualizo la vigencia o condiciones de tu subrogancia.",
            "Subrogancia actualizada",
            "Vigencia o condiciones de tu subrogancia actualizadas",
            "TI actualizó la vigencia o las condiciones de la subrogancia que ejerces en este ámbito institucional.",
            "Ingresa a SIGER y abre Notificaciones para revisar los cambios vigentes de tu subrogancia.",
            "Ver Notificaciones",
            "Recibes este aviso porque ejerces como subrogante en este acto.",
            false);
        put(m,"Se registro una subrogancia de tu funcion; tu cartera profesional no se transfiere.",
            "Subrogancia de tu función",
            "Se registró una subrogancia de tu función",
            "TI activó una subrogancia para tu función de jefatura durante la vigencia indicada. Tu cartera profesional no se transfiere automáticamente.",
            "Ingresa a SIGER y abre Notificaciones si necesitas consultar el registro de la subrogancia.",
            "Ver Notificaciones",
            "Recibes este aviso porque eres titular de la función subrogada.",
            false);
        put(m,"Retornan tus facultades; revisa los pendientes. No se cerro ningun Caso automaticamente.",
            "Retorno de facultades",
            "Retorno de tus facultades titulares",
            "Terminó la subrogancia de tu función y retomaste tus facultades en el ámbito institucional. Ningún Caso se cerró automáticamente.",
            "Ingresa a SIGER y revisa Notificaciones y tus bandejas pendientes para retomar la gestión.",
            "Ver Notificaciones",
            "Recibes este aviso porque eres titular de la función cuya subrogancia finalizó.",
            false);

        // --- Reasignacion de atencion directa y de cartera (4) ------------------------------------------------------
        put(m,"Se te reasignó la atención directa de un Requerimiento.",
            "Atención directa reasignada",
            "Se te reasignó la atención directa de un Requerimiento",
            "La jefatura principal reasignó a tu cargo la atención directa de este Requerimiento.",
            "Abre el Requerimiento en la bandeja Requerimientos (filtro A mi cargo) para revisar los antecedentes y continuar la gestión.",
            "Abrir Requerimiento",
            "Recibes este aviso porque fuiste designado(a) como nuevo(a) encargado(a) de la atención directa de este Requerimiento.",
            false);
        put(m,"La jefatura reasignó la atención de un Requerimiento; se conserva tu historial.",
            "Cambio de encargo de atención directa",
            "Cambio de encargo en Atención directa",
            "La jefatura principal reasignó la atención directa de este Requerimiento a otro funcionario. Tu historial y autoría se conservan íntegros.",
            "Abre el Requerimiento en SIGER si necesitas consultar el registro del cambio, según tus permisos vigentes.",
            "Abrir Requerimiento",
            "Recibes este aviso porque estabas a cargo de la atención directa de este Requerimiento.",
            false);
        put(m,"Tu cartera abierta en el ámbito fue reasignada; se conserva tu autoría histórica.",
            "Cartera reasignada",
            "Tu cartera abierta fue reasignada",
            "La jefatura de tu ámbito reasignó tu cartera de Casos abiertos y tareas pendientes a otro profesional. Tu autoría histórica se conserva íntegra.",
            "Abre la bandeja Casos en SIGER para verificar el estado actual de tu cartera.",
            "Ver Casos",
            "Recibes este aviso porque la reasignación de cartera correspondió a tus Casos y tareas abiertos en este ámbito.",
            false);
        put(m,"Se te reasignó una cartera de Casos y tareas en tu ámbito.",
            "Nueva cartera asignada",
            "Se te asignó una cartera de Casos y tareas",
            "La jefatura de tu ámbito te reasignó una cartera de Casos abiertos y tareas pendientes para continuar su gestión.",
            "Abre la bandeja Casos y tu bandeja Tareas en SIGER para revisar los registros asignados y acusar recibo.",
            "Ver Casos",
            "Recibes este aviso porque fuiste designado(a) como nuevo(a) responsable de esta cartera en tu ámbito.",
            false);

        CATALOG=Collections.unmodifiableMap(m);
    }

    private static void put(Map<String,Entry> map,String key,String subject,String title,String summary,String action,String buttonLabel,String reason,boolean highPriority){
        map.put(key,new Entry(subject,title,summary,action,buttonLabel,reason,highPriority));
    }

    /** Mapa de asuntos por texto de aviso (derivado del catalogo para MailOutbox.SUBJECTS). */
    static Map<String,String> subjects(){
        var out=new LinkedHashMap<String,String>(CATALOG.size());
        CATALOG.forEach((k,v)->out.put(k,v.subject()));
        return Collections.unmodifiableMap(out);
    }

    static Entry entry(String notice){
        return CATALOG.getOrDefault(notice,GENERIC);
    }

    /** Compone asunto, preheader y cuerpo HTML completo para un aviso interno. */
    static Composed compose(String notice,String recipientName,Context ctx,String targetUrl,String correlation,String communication,String environmentLabel){
        var e=entry(notice);
        String folio=ctx==null?null:clean(ctx.folio());
        String env=clean(environmentLabel);
        String subject=subject(e.subject(),folio,env);
        String preheader=preheader(e,folio);

        var body=new StringBuilder(1024);
        if(e.highPriority()){
            body.append(MailHtml.priorityBand(
                "NNA en riesgo inminente",
                "El ingreso del Formulario Público informa situación de riesgo inminente. Revisa y distribuye con prioridad."));
        }
        String name=clean(recipientName);
        body.append(MailHtml.greeting(name==null?"Estimado(a):":"Estimado(a) "+name+":"));
        body.append(MailHtml.eyebrow(e.highPriority()?"Ingreso prioritario":"Notificación institucional",e.highPriority()));
        body.append(MailHtml.heading(e.title()));
        body.append(MailHtml.paragraph(e.summary()));

        var rows=contextRows(ctx);
        if(!rows.isEmpty())body.append(MailHtml.contextTable(rows));

        if(targetUrl!=null&&!targetUrl.isBlank())body.append(MailHtml.button(e.buttonLabel(),targetUrl));
        else body.append(MailHtml.noLinkBox(NO_LINK_HINT));

        body.append(MailHtml.guidance(e.action(),e.reason()));

        if(communication!=null){
            body.append(MailHtml.divider()).append(communication);
        }

        String note=communication==null?MailOutbox.NO_PERSONAL_DATA:FormularioMail.CONFIDENTIAL;
        String footer=MailHtml.escape(note)+"<br>"+MailHtml.escape(NO_REPLY)+"<br>"+MailHtml.escape("Referencia: "+correlation);
        String html=MailHtml.document(subject,preheader,env,body.toString(),footer);
        return new Composed(subject,preheader,html);
    }

    static String subject(String event,String folio,String environmentLabel){
        String base=event==null?MailOutbox.SUBJECT:"SIGER · "+event+(folio==null?"":" · "+folio);
        return environmentLabel==null?base:"["+environmentLabel+"] "+base;
    }

    private static String preheader(Entry e,String folio){
        var parts=new ArrayList<String>(3);
        if(e.highPriority())parts.add("Prioridad alta");
        if(folio!=null)parts.add(folio);
        parts.add(e.summary());
        return String.join(" · ",parts);
    }

    private static List<Map.Entry<String,String>> contextRows(Context ctx){
        var rows=new ArrayList<Map.Entry<String,String>>(5);
        if(ctx==null)return rows;
        String kind=clean(ctx.kind());
        if(kind!=null)rows.add(Map.entry("Tipo de registro",KIND_LABELS.getOrDefault(kind,kind)));
        String folio=clean(ctx.folio());
        if(folio!=null)rows.add(Map.entry("Folio",folio));
        if("FLUJO".equals(kind)){
            String flowKind=clean(ctx.flowKind());
            if(flowKind!=null)rows.add(Map.entry("Tipo de petición",FLOW_LABELS.getOrDefault(flowKind,flowKind)));
            String origin=clean(ctx.originScopeName());
            if(origin!=null)rows.add(Map.entry("Ámbito de origen",origin));
            String target=clean(ctx.targetScopeName());
            if(target!=null)rows.add(Map.entry("Ámbito de destino",target));
        }else{
            String scope=clean(ctx.scopeName());
            if(scope!=null)rows.add(Map.entry("COM".equals(kind)?"Ámbito de origen":"Ámbito a cargo",scope));
        }
        if("SUBROGANCIA".equals(kind)){
            String validity=validity(ctx.subFromMs(),ctx.subUntilMs(),ctx.subIndefinite());
            if(validity!=null)rows.add(Map.entry("Vigencia",validity));
        }
        if(ctx.noticeAtMs()!=null&&ctx.noticeAtMs()>0){
            rows.add(Map.entry("Fecha y hora del aviso",formatDate(ctx.noticeAtMs())));
        }
        return rows;
    }

    static String validity(Long fromMs,Long untilMs,Boolean indefinite){
        if(fromMs==null)return null;
        String from=formatDate(fromMs);
        if(Boolean.TRUE.equals(indefinite))return "Desde "+from+" (indefinida)";
        if(untilMs!=null)return "Desde "+from+" hasta "+formatDate(untilMs);
        return "Desde "+from;
    }

    static String formatDate(long epochMs){
        return DATE.format(Instant.ofEpochMilli(epochMs));
    }

    private static String clean(String value){
        if(value==null)return null;
        String s=value.strip();
        return s.isEmpty()?null:s;
    }
}
