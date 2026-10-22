package com.example.cnc.dpm.cli;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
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
import com.cisco.epnm.performance.parser.xdepal.XDEPALDeviceOutput;

/**
 * TEMPLATE: CLI (XDEPAL generic CLI) parser.
 * Reads the output of {@code show processes cpu} and returns one record per location.
 * Replace the pattern, columns and sample with your own command.
 */
public final class ExampleCliParser implements Parser {

    private static final PerformanceLogger LOGGER = PerformanceLogger.getLogger(ExampleCliParser.class);

    static final String DEFAULT_LOCATION = "0/RP0/CPU0";

    private static final Pattern CPU_LINE = Pattern.compile(
            "(?i)CPU utilization for one minute:\\s*(\\d+)%;\\s*five minutes:\\s*(\\d+)%;\\s*fifteen minutes:\\s*(\\d+)%");

    // Property names must match the column names in custompolicy/custom_ExampleCliKpi.json.
    public static final GenericRecordProperty LOCATION = new GenericRecordProperty("location");
    public static final GenericRecordProperty CPU_1MIN = new GenericRecordProperty("cpu_1min");
    public static final GenericRecordProperty CPU_5MIN = new GenericRecordProperty("cpu_5min");
    public static final GenericRecordProperty CPU_15MIN = new GenericRecordProperty("cpu_15min");

    @Override
    public List<Record> parse(DeviceKey device, PolicyKey policy, Map<CommandKey, DeviceOutput> deviceResult) {
        List<Record> records = new ArrayList<>();
        if (deviceResult == null) {
            return records;
        }
        for (DeviceOutput output : deviceResult.values()) {
            if (!(output instanceof XDEPALDeviceOutput xdeOutput)) {
                continue;
            }
            Matcher m = CPU_LINE.matcher(cliResponse(xdeOutput.getXml()));
            if (m.find()) {
                KPIRecordImpl record = new KPIRecordImpl();
                record.put(LOCATION, DEFAULT_LOCATION);
                record.put(CPU_1MIN, Double.parseDouble(m.group(1)));
                record.put(CPU_5MIN, Double.parseDouble(m.group(2)));
                record.put(CPU_15MIN, Double.parseDouble(m.group(3)));
                records.add(record);
            }
        }
        return records;
    }

    /** Returns the CLI text inside the XDEPAL XML ({@code <response>} elements). */
    static String cliResponse(String xml) {
        if (xml == null || xml.isBlank()) {
            return "";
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
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < responses.getLength(); i++) {
                text.append(responses.item(i).getTextContent()).append('\n');
            }
            return text.toString();
        } catch (Exception e) {
            LOGGER.warn("Unable to parse XDEPAL XML response", e);
            return "";
        }
    }
}
