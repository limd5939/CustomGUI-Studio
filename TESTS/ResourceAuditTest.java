package dev.customgui;
import java.nio.file.*;
import java.util.*;
public class ResourceAuditTest {
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("cgui-audit");
        try{
            Files.write(root.resolve("used.png"),new byte[5]);
            Files.write(root.resolve("other.gif"),new byte[10]);
            Files.write(root.resolve("ignored.txt"),new byte[7]);
            var report=ResourceAudit.inspect(root,Set.of("used.png","missing.png","../bad.png"));
            if(report.entries().size()!=3||report.limited())throw new AssertionError();
            if(report.entries().stream().noneMatch(e->e.name().equals("used.png")&&e.referenced()&&e.bytes()==5))throw new AssertionError();
            if(report.entries().stream().noneMatch(e->e.name().equals("other.gif")&&!e.referenced()&&e.bytes()==10))throw new AssertionError();
            if(report.entries().stream().noneMatch(e->e.name().equals("missing.png")&&e.missing()))throw new AssertionError();
            if(!Files.exists(root.resolve("other.gif")))throw new AssertionError("audit must never delete");
            System.out.println("ResourceAuditTest PASS");
        }finally{try(var files=Files.walk(root)){for(Path p:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
