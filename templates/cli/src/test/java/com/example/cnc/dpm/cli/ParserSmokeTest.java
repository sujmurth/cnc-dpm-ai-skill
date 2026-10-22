package com.example.cnc.dpm.cli;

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

/** Replays a captured CLI output through the parser. Run with scripts/smoke-test.sh. */
public final class ParserSmokeTest {
    private ParserSmokeTest() {}

    public static void main(String[] args) throws Exception {
        String cli = "show processes cpu";
        String text;
        try (InputStream in = ParserSmokeTest.class.getResourceAsStream("/samples/show_processes_cpu.txt")) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        String xml = "<root><package><cliData><cliChunks><cliChunk><cli>" + escape(cli) + "</cli><response>"
                + escape(text) + "</response></cliChunk></cliChunks></cliData></package></root>";
        Map<CommandKey, DeviceOutput> result = new LinkedHashMap<>();
        result.put(CommandKeyFactory.createXDEPALCommandKey("run_generic_cli_command", "procedure",
                Map.of("cli_command", cli)), new XDEPALDeviceOutputImpl(xml, 123L));

        List<Record> records = new ExampleCliParser().parse(null, null, result);
        check(records.size() == 1, "expected 1 record, got " + records.size());
        Record r = records.get(0);
        check("0/RP0/CPU0".equals(r.getString(ExampleCliParser.LOCATION, null)), "location");
        check(r.getDouble(ExampleCliParser.CPU_1MIN, -1) == 4.0, "cpu_1min");
        check(r.getDouble(ExampleCliParser.CPU_5MIN, -1) == 3.0, "cpu_5min");
        check(r.getDouble(ExampleCliParser.CPU_15MIN, -1) == 2.0, "cpu_15min");
        System.out.println("Parser smoke test passed: " + r.getAsMap());
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\r", "&#13;");
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
