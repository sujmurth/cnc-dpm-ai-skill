package com.cisco.cw.custom.cisco.dropcounters;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import com.cisco.epnm.performance.DeviceKey;
import com.cisco.epnm.performance.PolicyKey;
import com.cisco.epnm.performance.log.PerformanceLogger;
import com.cisco.epnm.performance.parser.CommandKey;
import com.cisco.epnm.performance.parser.DeviceOutput;
import com.cisco.epnm.performance.parser.GenericRecordProperty;
import com.cisco.epnm.performance.parser.Parser;
import com.cisco.epnm.performance.parser.Record;
import com.cisco.epnm.performance.parser.impl.KPIRecordImpl;
import com.cisco.epnm.performance.parser.xdepal.XDEPALCommandKey;
import com.cisco.epnm.performance.parser.xdepal.XDEPALDeviceOutput;

/**
 * Parses IOS XR drop counters from the generic CLI XDEPAL procedure, one record per node location:
 * <ul>
 * <li>CEF drops: sum of the "... drops packets : N" lines of {@code show cef drops}</li>
 * <li>NPU trap drops: sum of the "Packets Dropped" column of
 * {@code show controllers npu stats traps-all instance all location all}</li>
 * <li>VOQ drops: sum of the "TC_n : N" lines of {@code show drops voq location all}</li>
 * <li>LPTS drops: sum of the "Dropped" column of {@code show lpts pifib hardware police location all}</li>
 * <li>Total drops: CEF + NPU + VOQ + LPTS</li>
 * </ul>
 * Values are the cumulative device counters, exactly as shown by the CLI.
 */
public final class CiscoIOSXRDropCountersParser implements Parser {

    private static final PerformanceLogger LOGGER =
            PerformanceLogger.getLogger(CiscoIOSXRDropCountersParser.class);

    static final String DEFAULT_LOCATION = "0/RP0/CPU0";

    private static final Pattern CEF_NODE = Pattern.compile("^Node:\\s*(\\S+)");
    private static final Pattern CEF_DROP = Pattern.compile("(?i)^.*\\bdrops\\s+packets\\s*:\\s*(\\d+)\\s*$");
    private static final Pattern TRAP_NODE = Pattern.compile("(?i)^Trap stats for\\s+(\\S+)");
    /** Trap row: name, NPU id, trap id ... accepted, dropped. */
    private static final Pattern TRAP_ROW = Pattern.compile("^(\\S.*?)\\s+\\d+\\s+\\d+\\s+\\S+.*\\s(\\d+)\\s+(\\d+)\\s*$");
    private static final Pattern DROPS_NODE = Pattern.compile("(?i)^Printing Drop Counters for node\\s+(\\S+)");
    private static final Pattern VOQ_TC = Pattern.compile("^TC_\\d+\\s*:\\s*(\\d+)\\s*$");
    private static final Pattern LPTS_NODE = Pattern.compile("(?i)^Node\\s+(\\S+?):?\\s*$");
    /** LPTS row: flow type, policer id, type, level, rate, burst, accepted, dropped, npu. */
    private static final Pattern LPTS_ROW =
            Pattern.compile("^(\\S+)\\s+\\d+\\s+\\S+\\s+\\S+\\s+\\d+\\s+\\d+\\s+(\\d+)\\s+(\\d+)\\s+\\S+\\s*$");
    private static final Pattern RESPONSE = Pattern.compile(
            "(?is)<(?:[A-Za-z0-9_.-]+:)?response[^>]*>(.*?)</(?:[A-Za-z0-9_.-]+:)?response>");

    public static final GenericRecordProperty LOCATION = new GenericRecordProperty("location");
    public static final GenericRecordProperty CEF_DROPS = new GenericRecordProperty("cef_drops");
    public static final GenericRecordProperty NPU_TRAP_DROPS = new GenericRecordProperty("npu_trap_drops");
    public static final GenericRecordProperty VOQ_DROPS = new GenericRecordProperty("voq_drops");
    public static final GenericRecordProperty LPTS_DROPS = new GenericRecordProperty("lpts_drops");
    public static final GenericRecordProperty TOTAL_DROPS = new GenericRecordProperty("total_drops");

    enum Section { UNKNOWN, CEF, NPU, VOQ, LPTS }

    @Override
    public List<Record> parse(DeviceKey device, PolicyKey policy, Map<CommandKey, DeviceOutput> deviceResult) {
        if (deviceResult == null || deviceResult.isEmpty()) {
            return List.of();
        }
        Map<String, Counters> countersByLocation = new LinkedHashMap<>();
        for (Map.Entry<CommandKey, DeviceOutput> entry : deviceResult.entrySet()) {
            if (!(entry.getValue() instanceof XDEPALDeviceOutput xdeOutput)) {
                continue;
            }
            CliPayload payload = extractPayload(xdeOutput.getXml());
            if (payload.response().isBlank()) {
                continue;
            }
            String command = commandOf(entry.getKey());
            if (command.isEmpty()) {
                command = payload.command();
            }
            Section section = sectionForCommand(command);
            if (section == Section.UNKNOWN) {
                section = sectionForContent(payload.response());
            }
            accumulate(section, payload.response(), countersByLocation);
        }
        return toRecords(countersByLocation);
    }

    private static String commandOf(CommandKey key) {
        if (key instanceof XDEPALCommandKey xdeKey && xdeKey.getFunctionParams() != null) {
            Object cli = xdeKey.getFunctionParams().get("cli_command");
            return cli == null ? "" : cli.toString();
        }
        return "";
    }

    static Section sectionForCommand(String command) {
        String c = command == null ? "" : command.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        if (c.startsWith("show cef") && c.contains("drops")) {
            return Section.CEF;
        }
        if (c.contains("npu stats traps")) {
            return Section.NPU;
        }
        if (c.startsWith("show drops voq")) {
            return Section.VOQ;
        }
        if (c.contains("lpts pifib hardware police")) {
            return Section.LPTS;
        }
        return Section.UNKNOWN;
    }

    static Section sectionForContent(String response) {
        if (response.contains("CEF Drop Statistics")) {
            return Section.CEF;
        }
        if (response.contains("Trap stats for")) {
            return Section.NPU;
        }
        if (response.contains("FlowType") && response.contains("Policer")) {
            return Section.LPTS;
        }
        if (response.contains("MODULE voq")) {
            return Section.VOQ;
        }
        return Section.UNKNOWN;
    }

    static void accumulate(Section section, String response, Map<String, Counters> countersByLocation) {
        if (section == Section.UNKNOWN) {
            return;
        }
        String location = DEFAULT_LOCATION;
        boolean voqModule = false;
        for (String rawLine : response.replace('\r', '\n').split("\n")) {
            String line = stripAnsi(rawLine).trim();
            if (line.isEmpty()) {
                continue;
            }
            switch (section) {
                case CEF -> {
                    Matcher node = CEF_NODE.matcher(line);
                    if (node.find()) {
                        location = node.group(1);
                        continue;
                    }
                    Matcher m = CEF_DROP.matcher(line);
                    if (m.matches()) {
                        counters(countersByLocation, location).cef += parse(m.group(1));
                    }
                }
                case NPU -> {
                    Matcher node = TRAP_NODE.matcher(line);
                    if (node.find()) {
                        location = node.group(1);
                        continue;
                    }
                    Matcher m = TRAP_ROW.matcher(line);
                    if (m.matches()) {
                        counters(countersByLocation, location).npu += parse(m.group(3));
                    }
                }
                case VOQ -> {
                    Matcher node = DROPS_NODE.matcher(line);
                    if (node.find()) {
                        location = node.group(1);
                        voqModule = false;
                        continue;
                    }
                    if (line.startsWith("MODULE")) {
                        voqModule = line.toLowerCase(Locale.ROOT).contains("voq");
                        counters(countersByLocation, location);
                        continue;
                    }
                    Matcher m = VOQ_TC.matcher(line);
                    if (voqModule && m.matches()) {
                        counters(countersByLocation, location).voq += parse(m.group(1));
                    }
                }
                case LPTS -> {
                    Matcher node = LPTS_NODE.matcher(line);
                    if (node.matches()) {
                        location = node.group(1);
                        continue;
                    }
                    Matcher m = LPTS_ROW.matcher(line);
                    if (m.matches()) {
                        counters(countersByLocation, location).lpts += parse(m.group(3));
                    }
                }
                default -> { }
            }
        }
    }

    private static Counters counters(Map<String, Counters> countersByLocation, String location) {
        return countersByLocation.computeIfAbsent(location, ignored -> new Counters());
    }

    private static long parse(String digits) {
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static List<Record> toRecords(Map<String, Counters> countersByLocation) {
        List<Record> records = new ArrayList<>();
        for (Map.Entry<String, Counters> entry : countersByLocation.entrySet()) {
            Counters c = entry.getValue();
            KPIRecordImpl record = new KPIRecordImpl();
            record.put(LOCATION, entry.getKey());
            record.put(CEF_DROPS, c.cef);
            record.put(NPU_TRAP_DROPS, c.npu);
            record.put(VOQ_DROPS, c.voq);
            record.put(LPTS_DROPS, c.lpts);
            record.put(TOTAL_DROPS, c.cef + c.npu + c.voq + c.lpts);
            records.add(record);
        }
        return records;
    }

    private static CliPayload extractPayload(String xml) {
        if (xml == null || xml.isBlank()) {
            return new CliPayload("", "");
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            Document document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
            NodeList responses = document.getElementsByTagNameNS("*", "response");
            NodeList commands = document.getElementsByTagNameNS("*", "cli");
            StringBuilder response = new StringBuilder();
            for (int i = 0; i < responses.getLength(); i++) {
                response.append(responses.item(i).getTextContent()).append('\n');
            }
            String command = commands.getLength() == 0 ? "" : commands.item(0).getTextContent();
            return new CliPayload(command, response.toString());
        } catch (Exception e) {
            LOGGER.warn("Unable to parse XDEPAL XML response; using fallback extraction", e);
            Matcher responseMatcher = RESPONSE.matcher(xml);
            String response = responseMatcher.find() ? unescapeXml(responseMatcher.group(1)) : xml;
            return new CliPayload("", response);
        }
    }

    private static String unescapeXml(String value) {
        return value.replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&apos;", "'")
                .replace("&amp;", "&");
    }

    private static String stripAnsi(String value) {
        return value.replaceAll("\\u001B\\[[;\\d]*m", "");
    }

    private record CliPayload(String command, String response) {}

    static final class Counters {
        long cef;
        long npu;
        long voq;
        long lpts;
    }
}
