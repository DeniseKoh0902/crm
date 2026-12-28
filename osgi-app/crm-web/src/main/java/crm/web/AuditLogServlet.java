package crm.web;

import crm.api.customer.AuditEntry;
import crm.api.customer.AuditLogService;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.osgi.framework.ServiceReference;
import org.osgi.service.component.ComponentContext;

/**
 * UC-5 Audit User Activity page, served at /audit by Felix HTTP Jetty (HTTP Whiteboard).
 *
 * Declared in OSGI-INF/audit-servlet.xml. Like AgeCalculatorOSGiClient in the lecture, it gets
 * AuditLogService from the OSGi service registry: gotService/lostService are called when
 * crm-customer's service appears or disappears, and locateService looks it up on each request.
 */
public class AuditLogServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    /** Action types recorded by Module 1 (UC-5 description). */
    private static final String[] ACTIONS = {
        "LOGIN", "LOGIN_FAILED", "LOGOUT",
        "CREATE_CUSTOMER", "UPDATE_CUSTOMER", "DELETE_CUSTOMER", "MERGE_CUSTOMERS",
        "IMPORT_CSV", "EXPORT_CSV",
        "CREATE_SEGMENT", "UPDATE_SEGMENT", "DELETE_SEGMENT",
        "CREATE_USER", "CHANGE_USER_ROLE", "CHANGE_USER_STATUS"
    };

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private volatile ComponentContext context;
    private volatile ServiceReference<?> reference;

    // ----- Declarative Services life cycle (names match audit-servlet.xml) -----

    protected void activate(ComponentContext context) {
        this.context = context;
        System.out.println("[crm-web] Audit log page available at /audit");
    }

    protected void gotService(ServiceReference<?> reference) {
        this.reference = reference;
        System.out.println("[crm-web] AuditLogService BOUND");
    }

    protected void lostService(ServiceReference<?> reference) {
        if (this.reference == reference) {
            this.reference = null;
        }
        System.out.println("[crm-web] AuditLogService UNBOUND");
    }

    /** Looks the service up in the registry; null while crm-customer is stopped. */
    private AuditLogService auditLog() {
        ComponentContext ctx = context;
        ServiceReference<?> ref = reference;
        if (ctx == null || ref == null) return null;
        return (AuditLogService) ctx.locateService("AuditLog", ref);
    }

    // ----- HTTP -----

    /** Shows the filters and the matching entries. */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        PrintWriter out = resp.getWriter();
        out.print(Html.header("Audit Log"));

        AuditLogService audit = auditLog();
        if (audit == null) {
            out.print("<div class=\"msg warn\"><b>Audit log service unavailable.</b> "
                + "The crm-customer bundle is stopped. Start it in the Felix console, then refresh.</div>");
            out.print(Html.footer());
            return;
        }

        if ("1".equals(req.getParameter("added"))) {
            out.print("<div class=\"msg ok\">Entry recorded.</div>");
        }

        String user = trimToNull(req.getParameter("user"));
        String action = trimToNull(req.getParameter("action"));
        String keyword = trimToNull(req.getParameter("keyword"));
        String fromText = trimToNull(req.getParameter("from"));
        String toText = trimToNull(req.getParameter("to"));

        List<AuditEntry> entries = null;
        String error = null;
        try {
            LocalDate from = fromText == null ? null : LocalDate.parse(fromText);
            LocalDate to = toText == null ? null : LocalDate.parse(toText);
            entries = audit.search(user, action, from, to, keyword);
        } catch (DateTimeParseException e) {
            error = "Dates must be in the format yyyy-mm-dd.";
        } catch (IllegalArgumentException e) {
            error = e.getMessage();   // e.g. "End date must be on or after the start date."
        }

        // Search form (UC-5 main flow steps 3-4)
        out.print("<div class=\"card\"><h2>Audit Log</h2>"
            + "<form class=\"row\" method=\"get\" action=\"/audit\">"
            + "<label>User<input name=\"user\" value=\"" + Html.esc(user) + "\"></label>"
            + "<label>Action" + actionSelect("action", action, true) + "</label>"
            + "<label>From<input type=\"date\" name=\"from\" value=\"" + Html.esc(fromText) + "\"></label>"
            + "<label>To<input type=\"date\" name=\"to\" value=\"" + Html.esc(toText) + "\"></label>"
            + "<label>Keyword<input name=\"keyword\" value=\"" + Html.esc(keyword) + "\"></label>"
            + "<button type=\"submit\">Search</button>"
            + "<a class=\"btn grey\" href=\"/audit\">Clear</a>"
            + "</form></div>");

        // Results (UC-5 main flow steps 5-6 and exception flows)
        out.print("<div class=\"card\">");
        if (error != null) {
            out.print("<div class=\"msg err\">" + Html.esc(error) + "</div>");
        } else if (entries.isEmpty()) {
            out.print("<p class=\"muted\">No activity found for these filters.</p>");
        } else {
            out.print("<p class=\"muted\">" + entries.size() + " entr" + (entries.size() == 1 ? "y" : "ies") + " found, newest first.</p>");
            out.print("<table><tr><th>Date and time</th><th>User</th><th>Action</th><th>Affected record</th><th>Details</th></tr>");
            for (AuditEntry e : entries) {
                out.print("<tr><td>" + Html.esc(e.getTime().format(TIME)) + "</td>"
                    + "<td>" + Html.esc(e.getUsername()) + "</td>"
                    + "<td>" + Html.esc(e.getAction()) + "</td>"
                    + "<td>" + Html.esc(e.getTarget()) + "</td>"
                    + "<td>" + Html.esc(e.getDetails()) + "</td></tr>");
            }
            out.print("</table>");
        }
        out.print("</div>");

        // Test form: other Module 1 features will record entries automatically once they exist.
        out.print("<div class=\"card\"><h2>Record a test entry</h2>"
            + "<p class=\"muted\">For the demo, until segments, merge and CSV import record their own entries.</p>"
            + "<form class=\"row\" method=\"post\" action=\"/audit\">"
            + "<label>User<input name=\"user\" required></label>"
            + "<label>Action" + actionSelect("action", null, false) + "</label>"
            + "<label>Affected record<input name=\"target\" placeholder=\"Customer #12\"></label>"
            + "<label>Details<input name=\"details\"></label>"
            + "<button type=\"submit\">Record</button>"
            + "</form></div>");

        out.print(Html.footer());
    }

    /** Records a test entry, then redirects back to the list (so a refresh does not record it twice). */
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        req.setCharacterEncoding("UTF-8");
        AuditLogService audit = auditLog();
        if (audit == null) {
            resp.sendRedirect("/audit");
            return;
        }
        String user = trimToNull(req.getParameter("user"));
        String action = trimToNull(req.getParameter("action"));
        if (user == null || action == null) {
            resp.sendRedirect("/audit");
            return;
        }
        audit.record(user, action,
                     trimToNull(req.getParameter("target")),
                     trimToNull(req.getParameter("details")));
        resp.sendRedirect("/audit?added=1");
    }

    // ----- helpers -----

    private static String actionSelect(String name, String selected, boolean allowAny) {
        StringBuilder sb = new StringBuilder("<select name=\"" + name + "\">");
        if (allowAny) sb.append("<option value=\"\">Any</option>");
        for (String a : ACTIONS) {
            sb.append("<option value=\"").append(a).append('"')
              .append(a.equals(selected) ? " selected" : "")
              .append('>').append(a).append("</option>");
        }
        return sb.append("</select>").toString();
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        s = s.trim();
        return s.isEmpty() ? null : s;
    }
}
