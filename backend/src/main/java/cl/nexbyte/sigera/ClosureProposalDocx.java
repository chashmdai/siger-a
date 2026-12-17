package cl.nexbyte.sigera;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.*;

/**
 * Motor OOXML para la propuesta de cierre de requerimiento (1.0.2). Usa solo la biblioteca estandar de Java:
 * conserva integro el paquete DOCX (estilos, encabezados, pies de pagina, imagenes, relaciones y texto institucional),
 * reagrupa marcadores partidos por Word/LibreOffice, valida los marcadores obligatorios, expande las gestiones en el
 * parrafo de lista y agrega el bloque de firma despues de "Atte." cuando la plantilla no incluye marcadores de firma.
 */
final class ClosureProposalDocx {
    static final String W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    static final String XML_NS = "http://www.w3.org/XML/1998/namespace";
    static final String DOCX_CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    static final String M_FOLIO = "{{FOLIO_REQ}}";
    static final String M_CITY = "{{CIUDAD}}";
    static final String M_DAY = "{{DIA}}";
    static final String M_MONTH = "{{MES}}";
    static final String M_YEAR = "{{ANIO}}";
    static final String M_REQUESTER = "{{NOMBRE_REQUIRENTE}}";
    static final String M_ART4 = "{{LETRAS_ART4}}";
    static final String M_ACTIONS = "{{GESTIONES}}";

    static final String M_SIGNER_NAME = "{{FIRMANTE_NOMBRE}}";
    static final String M_SIGNER_ROLE = "{{FIRMANTE_CARGO}}";
    static final String M_SIGNER_INST = "{{FIRMANTE_INSTITUCION}}";

    static final List<String> REQUIRED_MARKERS = List.of(
        M_FOLIO, M_CITY, M_DAY, M_MONTH, M_YEAR, M_REQUESTER, M_ART4, M_ACTIONS
    );
    static final List<String> SIGNER_MARKERS = List.of(
        M_SIGNER_NAME, M_SIGNER_ROLE, M_SIGNER_INST
    );
    static final Set<String> KNOWN_MARKERS = Set.of(
        M_FOLIO, M_CITY, M_DAY, M_MONTH, M_YEAR, M_REQUESTER, M_ART4, M_ACTIONS,
        M_SIGNER_NAME, M_SIGNER_ROLE, M_SIGNER_INST
    );
    static final Set<String> HEADER_FOOTER_MARKERS = Set.of(
        M_FOLIO, M_CITY, M_DAY, M_MONTH, M_YEAR, M_REQUESTER, M_ART4
    );
    private static final int MAX_ZIP_ENTRIES = 200;
    private static final long MAX_UNCOMPRESSED_BYTES = 20L * 1024L * 1024L;
    private static final Pattern MARKER_PATTERN = Pattern.compile("\\{\\{[A-Z0-9_]+\\}\\}");
    private static final Pattern ANY_MARKER_PATTERN = Pattern.compile("\\{\\{[^\\{\\}]*\\}\\}");

    record Values(
        String folio,
        String city,
        String day,
        String month,
        String year,
        String requesterName,
        String art4Letters,
        List<String> actions,
        String signerName,
        String signerRole,
        String signerInstitution
    ) {}

    private ClosureProposalDocx() {}

    static byte[] render(byte[] templateBytes, Values values) {
        Map<String, byte[]> entries = readZip(templateBytes);
        byte[] documentXml = entries.get("word/document.xml");
        if (documentXml == null) {
            throw new Problem(409, "La plantilla DOCX no es válida: falta word/document.xml.");
        }

        Map<String, String> scalar = new LinkedHashMap<>();
        scalar.put(M_FOLIO, singleLineOrDefault(values.folio(), "XX"));
        scalar.put(M_CITY, singleLineOrDefault(values.city(), "XX"));
        scalar.put(M_DAY, singleLineOrDefault(values.day(), "XX"));
        scalar.put(M_MONTH, singleLineOrDefault(values.month(), "XX"));
        scalar.put(M_YEAR, singleLineOrDefault(values.year(), "XX"));
        scalar.put(M_REQUESTER, singleLineOrDefault(values.requesterName(), "XX"));
        scalar.put(M_ART4, singleLineOrDefault(values.art4Letters(), "XX"));

        String signerName = singleLineOrDefault(values.signerName(), "XX");
        String signerRole = singleLineOrDefault(values.signerRole(), "XX");
        String signerInst = singleLineOrDefault(values.signerInstitution(), "XX");

        List<String> cleanActions = new ArrayList<>();
        if (values.actions() != null) {
            for (String item : values.actions()) {
                String cleaned = sanitizeSingleLine(item);
                if (!cleaned.isEmpty()) cleanActions.add(cleaned);
            }
        }
        if (cleanActions.isEmpty()) cleanActions.add("XX");

        Document doc = parseXml(documentXml);
        normalizeSplitMarkers(doc);

        String allText = collectParagraphText(doc);
        validateUnknownMarkers(allText, KNOWN_MARKERS);

        List<String> missing = new ArrayList<>();
        for (String marker : REQUIRED_MARKERS) {
            if (!allText.contains(marker)) missing.add(marker);
        }
        if (!missing.isEmpty()) {
            throw new Problem(409, "La plantilla de propuesta de cierre no es válida: faltan marcadores obligatorios (" + String.join(", ", missing) + ").");
        }

        List<String> missingSigner = new ArrayList<>();
        for (String marker : SIGNER_MARKERS) {
            if (!allText.contains(marker)) missingSigner.add(marker);
        }
        if (!missingSigner.isEmpty() && missingSigner.size() < SIGNER_MARKERS.size()) {
            throw new Problem(409, "La plantilla de propuesta de cierre tiene un bloque de firma incompleto: faltan " + String.join(", ", missingSigner) + ".");
        }
        boolean hasExplicitSigner = missingSigner.isEmpty();
        Map<String, String> allScalar = new LinkedHashMap<>(scalar);
        if (hasExplicitSigner) {
            allScalar.put(M_SIGNER_NAME, signerName);
            allScalar.put(M_SIGNER_ROLE, signerRole);
            allScalar.put(M_SIGNER_INST, signerInst);
        }

        replaceScalars(doc, allScalar);
        expandActions(doc, cleanActions);
        if (!hasExplicitSigner) {
            appendSignatureBlock(doc, signerName, signerRole, signerInst);
        }

        entries.put("word/document.xml", writeXml(doc));

        // Valida y sustituye marcadores escalares en encabezados o pies si una plantilla personalizada los incluye.
        for (String name : new ArrayList<>(entries.keySet())) {
            if ((name.startsWith("word/header") || name.startsWith("word/footer")) && name.endsWith(".xml")) {
                Document part = parseXml(entries.get(name));
                normalizeSplitMarkers(part);
                String partText = collectParagraphText(part);
                validateUnknownMarkers(partText, HEADER_FOOTER_MARKERS);
                if (replaceScalars(part, scalar)) {
                    entries.put(name, writeXml(part));
                }
            }
        }

        return writeZip(entries);
    }

    /** Rechaza cualquier marcador {{...}} que no pertenezca al conjunto admitido por el contrato de plantilla. */
    private static void validateUnknownMarkers(String text, Set<String> allowed) {
        Matcher m = ANY_MARKER_PATTERN.matcher(text);
        var unknown = new LinkedHashSet<String>();
        while (m.find()) {
            String token = m.group();
            if (!allowed.contains(token)) unknown.add(token);
        }
        if (!unknown.isEmpty()) {
            throw new Problem(409, "La plantilla de propuesta de cierre contiene marcadores no reconocidos (" + String.join(", ", unknown) + ").");
        }
    }

    /** Elimina caracteres de control XML 1.0 invalidos y compacta saltos de linea en una sola linea limpia. */
    static String sanitizeSingleLine(String raw) {
        if (raw == null) return "";
        StringBuilder out = new StringBuilder(raw.length());
        raw.codePoints().forEach(cp -> {
            if (cp == '\r' || cp == '\n' || cp == '\t') {
                out.append(' ');
            } else if (cp >= 0x20 && cp != 0x7F && (cp <= 0xD7FF || (cp >= 0xE000 && cp <= 0xFFFD) || (cp >= 0x10000 && cp <= 0x10FFFF))) {
                out.appendCodePoint(cp);
            }
        });
        return out.toString().replaceAll(" +", " ").strip();
    }

    private static String singleLineOrDefault(String raw, String fallback) {
        String s = sanitizeSingleLine(raw);
        return s.isEmpty() ? fallback : s;
    }

    private static Map<String, byte[]> readZip(byte[] data) {
        if (data == null || data.length < 4) {
            throw new Problem(409, "La plantilla DOCX está vacía o dañada.");
        }
        Map<String, byte[]> entries = new LinkedHashMap<>();
        long total = 0;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(data), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                if (entries.size() >= MAX_ZIP_ENTRIES) {
                    throw new Problem(409, "La plantilla DOCX supera el número máximo de entradas permitido.");
                }
                String name = entry.getName();
                if (name.contains("..") || name.startsWith("/") || name.startsWith("\\")) {
                    throw new Problem(409, "La plantilla DOCX contiene rutas no permitidas.");
                }
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = zis.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_UNCOMPRESSED_BYTES) {
                        throw new Problem(409, "La plantilla DOCX supera el tamaño máximo admitido.");
                    }
                    baos.write(buf, 0, n);
                }
                entries.put(name, baos.toByteArray());
                zis.closeEntry();
            }
        } catch (Problem p) {
            throw p;
        } catch (IOException e) {
            throw new Problem(409, "La plantilla DOCX no es un archivo Word válido.");
        }
        return entries;
    }

    private static byte[] writeZip(Map<String, byte[]> entries) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            for (var e : entries.entrySet()) {
                ZipEntry ze = new ZipEntry(e.getKey());
                zos.putNextEntry(ze);
                zos.write(e.getValue());
                zos.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    private static Document parseXml(byte[] xmlBytes) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xmlBytes));
        } catch (Exception e) {
            throw new Problem(409, "La plantilla DOCX contiene XML inválido.");
        }
    }

    private static byte[] writeXml(Document doc) {
        try {
            TransformerFactory tf = TransformerFactory.newInstance();
            tf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            try {
                tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
                tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            } catch (IllegalArgumentException ignored) {}
            var transformer = tf.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.STANDALONE, "yes");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            transformer.transform(new DOMSource(doc), new StreamResult(out));
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("No fue posible serializar el documento Word.", e);
        }
    }

    /**
     * Reagrupa marcadores {{...}} cuando Word o LibreOffice los dividieron en multiples nodos <w:r><w:t> dentro del
     * mismo parrafo. Solo consolida los nodos de texto que participan en un marcador partido, preservando el resto de
     * runs, estilos, tabulaciones e hipervinculos del parrafo.
     */
    private static void normalizeSplitMarkers(Document doc) {
        NodeList paragraphs = doc.getElementsByTagNameNS(W_NS, "p");
        for (int i = 0; i < paragraphs.getLength(); i++) {
            Element p = (Element) paragraphs.item(i);
            List<Element> tNodes = textNodesOf(p);
            if (tNodes.size() < 2) continue;

            // Repite mientras exista un marcador {{...}} repartido entre varios <w:t>
            boolean changed = true;
            while (changed) {
                changed = false;
                StringBuilder full = new StringBuilder();
                int[] starts = new int[tNodes.size()];
                int[] ends = new int[tNodes.size()];
                for (int idx = 0; idx < tNodes.size(); idx++) {
                    starts[idx] = full.length();
                    full.append(tNodes.get(idx).getTextContent());
                    ends[idx] = full.length();
                }
                String joined = full.toString();
                int open = joined.indexOf("{{");
                while (open >= 0) {
                    int close = joined.indexOf("}}", open + 2);
                    if (close < 0) break;
                    int markerEnd = close + 2;
                    int firstIdx = indexAt(starts, ends, open);
                    int lastIdx = indexAt(starts, ends, markerEnd - 1);
                    if (firstIdx >= 0 && lastIdx > firstIdx) {
                        // Mueve el texto completo del tramo [firstIdx..lastIdx] al primer <w:t> y vacia los siguientes.
                        Element first = tNodes.get(firstIdx);
                        StringBuilder merged = new StringBuilder();
                        for (int k = firstIdx; k <= lastIdx; k++) {
                            merged.append(tNodes.get(k).getTextContent());
                            if (k > firstIdx) tNodes.get(k).setTextContent("");
                        }
                        first.setTextContent(merged.toString());
                        first.setAttributeNS(XML_NS, "xml:space", "preserve");
                        changed = true;
                        break;
                    }
                    open = joined.indexOf("{{", markerEnd);
                }
            }
        }
    }

    private static int indexAt(int[] starts, int[] ends, int pos) {
        for (int i = 0; i < starts.length; i++) {
            if (pos >= starts[i] && pos < ends[i]) return i;
        }
        return -1;
    }

    private static List<Element> textNodesOf(Element p) {
        List<Element> out = new ArrayList<>();
        NodeList children = p.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child instanceof Element el && W_NS.equals(el.getNamespaceURI()) && "r".equals(el.getLocalName())) {
                NodeList rChildren = el.getChildNodes();
                for (int j = 0; j < rChildren.getLength(); j++) {
                    Node rc = rChildren.item(j);
                    if (rc instanceof Element t && W_NS.equals(t.getNamespaceURI()) && "t".equals(t.getLocalName())) {
                        out.add(t);
                    }
                }
            }
        }
        return out;
    }

    private static String collectParagraphText(Document doc) {
        StringBuilder sb = new StringBuilder();
        NodeList ts = doc.getElementsByTagNameNS(W_NS, "t");
        for (int i = 0; i < ts.getLength(); i++) {
            sb.append(ts.item(i).getTextContent());
        }
        return sb.toString();
    }

    private static void expandActions(Document doc, List<String> actions) {
        NodeList paragraphs = doc.getElementsByTagNameNS(W_NS, "p");
        List<Element> targets = new ArrayList<>();
        for (int i = 0; i < paragraphs.getLength(); i++) {
            Element p = (Element) paragraphs.item(i);
            if (p.getTextContent().contains(M_ACTIONS)) targets.add(p);
        }
        for (Element templateP : targets) {
            Node parent = templateP.getParentNode();
            for (String action : actions) {
                Element clone = (Element) templateP.cloneNode(true);
                replaceInElement(clone, Map.of(M_ACTIONS, action));
                parent.insertBefore(clone, templateP);
            }
            parent.removeChild(templateP);
        }
    }

    private static boolean replaceScalars(Document doc, Map<String, String> values) {
        return replaceInElement(doc.getDocumentElement(), values);
    }

    private static boolean replaceInElement(Element root, Map<String, String> values) {
        boolean any = false;
        NodeList ts = root.getElementsByTagNameNS(W_NS, "t");
        for (int i = 0; i < ts.getLength(); i++) {
            Element t = (Element) ts.item(i);
            String original = t.getTextContent();
            if (!original.contains("{{")) continue;
            String updated = replaceSinglePass(original, values);
            if (!updated.equals(original)) {
                t.setTextContent(updated);
                if (updated.startsWith(" ") || updated.endsWith(" ")) {
                    t.setAttributeNS(XML_NS, "xml:space", "preserve");
                }
                any = true;
            }
        }
        return any;
    }

    /** Sustituye marcadores en una sola pasada para impedir expansion recursiva de datos ingresados por el usuario. */
    private static String replaceSinglePass(String text, Map<String, String> values) {
        Matcher m = MARKER_PATTERN.matcher(text);
        StringBuilder sb = new StringBuilder(text.length());
        while (m.find()) {
            String replacement = values.get(m.group());
            m.appendReplacement(sb, Matcher.quoteReplacement(replacement != null ? replacement : m.group()));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Inserta el bloque de firma centrado en Cabin 11 pt negrita antes de <w:sectPr> (despues de "Atte."). */
    private static void appendSignatureBlock(Document doc, String name, String role, String institution) {
        NodeList bodies = doc.getElementsByTagNameNS(W_NS, "body");
        if (bodies.getLength() == 0) {
            throw new Problem(409, "La plantilla DOCX no contiene cuerpo de documento.");
        }
        Element body = (Element) bodies.item(0);
        Element sectPr = null;
        NodeList children = body.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node n = children.item(i);
            if (n instanceof Element el && W_NS.equals(el.getNamespaceURI()) && "sectPr".equals(el.getLocalName())) {
                sectPr = el;
                break;
            }
        }
        Element pName = signatureParagraph(doc, name, 720, 40);
        Element pRole = signatureParagraph(doc, role, 0, 40);
        Element pInst = signatureParagraph(doc, institution, 0, 0);
        if (sectPr != null) {
            body.insertBefore(pName, sectPr);
            body.insertBefore(pRole, sectPr);
            body.insertBefore(pInst, sectPr);
        } else {
            body.appendChild(pName);
            body.appendChild(pRole);
            body.appendChild(pInst);
        }
    }

    private static Element signatureParagraph(Document doc, String text, int spaceBefore, int spaceAfter) {
        Element p = doc.createElementNS(W_NS, "w:p");
        Element pPr = doc.createElementNS(W_NS, "w:pPr");

        Element pStyle = doc.createElementNS(W_NS, "w:pStyle");
        pStyle.setAttributeNS(W_NS, "w:val", "Normal");
        pPr.appendChild(pStyle);

        Element spacing = doc.createElementNS(W_NS, "w:spacing");
        spacing.setAttributeNS(W_NS, "w:before", String.valueOf(spaceBefore));
        spacing.setAttributeNS(W_NS, "w:after", String.valueOf(spaceAfter));
        pPr.appendChild(spacing);

        Element jc = doc.createElementNS(W_NS, "w:jc");
        jc.setAttributeNS(W_NS, "w:val", "center");
        pPr.appendChild(jc);

        pPr.appendChild(signatureRunProps(doc));
        p.appendChild(pPr);

        Element r = doc.createElementNS(W_NS, "w:r");
        r.appendChild(signatureRunProps(doc));
        Element t = doc.createElementNS(W_NS, "w:t");
        t.setTextContent(text);
        if (text.startsWith(" ") || text.endsWith(" ")) {
            t.setAttributeNS(XML_NS, "xml:space", "preserve");
        }
        r.appendChild(t);
        p.appendChild(r);
        return p;
    }

    private static Element signatureRunProps(Document doc) {
        Element rPr = doc.createElementNS(W_NS, "w:rPr");
        Element fonts = doc.createElementNS(W_NS, "w:rFonts");
        fonts.setAttributeNS(W_NS, "w:ascii", "Cabin");
        fonts.setAttributeNS(W_NS, "w:hAnsi", "Cabin");
        rPr.appendChild(fonts);
        rPr.appendChild(doc.createElementNS(W_NS, "w:b"));
        rPr.appendChild(doc.createElementNS(W_NS, "w:bCs"));
        Element sz = doc.createElementNS(W_NS, "w:sz");
        sz.setAttributeNS(W_NS, "w:val", "22");
        rPr.appendChild(sz);
        Element szCs = doc.createElementNS(W_NS, "w:szCs");
        szCs.setAttributeNS(W_NS, "w:val", "22");
        rPr.appendChild(szCs);
        Element lang = doc.createElementNS(W_NS, "w:lang");
        lang.setAttributeNS(W_NS, "w:val", "es-CL");
        rPr.appendChild(lang);
        return rPr;
    }
}
