package com.cisco.cw.custom.cisco.dropcounters;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.cisco.epnm.performance.parser.CommandKey;
import com.cisco.epnm.performance.parser.DeviceOutput;
import com.cisco.epnm.performance.parser.Record;
import com.cisco.epnm.performance.parser.impl.CommandKeyFactory;
import com.cisco.epnm.performance.parser.xdepal.XDEPALDeviceOutputImpl;

/**
 * Replays real Cisco 8201 (IOS XR) CLI captures through the parser; run with the Maven test classpath.
 * Expected values were computed independently from the same captures.
 */
public final class ParserSmokeTest {
    private ParserSmokeTest() {}

    public static void main(String[] args) throws IOException {
        Map<CommandKey, DeviceOutput> result = new LinkedHashMap<>();
        add(result, "show cef drops", "show_cef_drops.txt");
        add(result, "show controllers npu stats traps-all instance all location all", "show_npu_traps_all.txt");
        add(result, "show drops voq location all", "show_drops_voq.txt");
        add(result, "show lpts pifib hardware police location all", "show_lpts_police.txt");

        List<Record> records = new CiscoIOSXRDropCountersParser().parse(null, null, result);
        if (records.size() != 1) {
            throw new AssertionError("Expected one location record, got " + records.size() + ": " + records);
        }
        Record r = records.get(0);
        check(r.getString(CiscoIOSXRDropCountersParser.LOCATION, ""), "0/RP0/CPU0", "location");
        check(r.getLong(CiscoIOSXRDropCountersParser.CEF_DROPS, -1), 14752033512734L, "cef");
        check(r.getLong(CiscoIOSXRDropCountersParser.NPU_TRAP_DROPS, -1), 22182250663166L, "npu");
        check(r.getLong(CiscoIOSXRDropCountersParser.VOQ_DROPS, -1), 2603L, "voq");
        check(r.getLong(CiscoIOSXRDropCountersParser.LPTS_DROPS, -1), 0L, "lpts");
        check(r.getLong(CiscoIOSXRDropCountersParser.TOTAL_DROPS, -1), 36934284178503L, "total");
        System.out.println("Parser smoke test passed: " + r.getAsMap());
    }

    private static void add(Map<CommandKey, DeviceOutput> result, String cli, String sample) throws IOException {
        String text;
        try (InputStream in = ParserSmokeTest.class.getResourceAsStream("/samples/" + sample)) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        String xml = "<root><package><cliData><cliChunks><cliChunk><cli>" + escape(cli) + "</cli><response>"
                + escape(text) + "</response></cliChunk></cliChunks></cliData></package></root>";
        result.put(CommandKeyFactory.createXDEPALCommandKey("run_generic_cli_command", "procedure",
                Map.of("cli_command", cli)), new XDEPALDeviceOutputImpl(xml, 123L));
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\r", "&#13;");
    }

    private static void check(Object actual, Object expected, String what) {
        if (!expected.equals(actual)) {
            throw new AssertionError(what + ": expected " + expected + " but was " + actual);
        }
    }
}
