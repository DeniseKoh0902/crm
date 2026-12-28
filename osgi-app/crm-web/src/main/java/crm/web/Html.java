package crm.web;

/** Shared page layout and HTML escaping for the crm-web pages. */
final class Html {

    private Html() { }

    /** Escapes text before it is written into a page, so user input cannot inject HTML or scripts. */
    static String esc(Object value) {
        if (value == null) return "";
        String s = value.toString();
        StringBuilder out = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case '&': out.append("&amp;"); break;
                case '<': out.append("&lt;"); break;
                case '>': out.append("&gt;"); break;
                case '"': out.append("&quot;"); break;
                case '\'': out.append("&#39;"); break;
                default: out.append(c);
            }
        }
        return out.toString();
    }

    /** Start of every page: head, styles, top bar and menu. */
    static String header(String title) {
        return "<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"UTF-8\">"
            + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
            + "<title>" + esc(title) + " - CRM (OSGi)</title><style>"
            + "body{margin:0;font-family:Segoe UI,Arial,sans-serif;background:#f4f6f9;color:#263238}"
            + ".top{background:#1e88e5;color:#fff;padding:14px 24px;font-size:18px}"
            + ".top small{opacity:.8;font-size:13px;margin-left:8px}"
            + ".layout{display:flex}"
            + ".menu{width:220px;background:#fff;min-height:calc(100vh - 50px);border-right:1px solid #e0e0e0;padding:16px 0}"
            + ".menu h4{margin:12px 20px 6px;font-size:12px;color:#90a4ae;text-transform:uppercase}"
            + ".menu a{display:block;padding:8px 20px;color:#37474f;text-decoration:none}"
            + ".menu a.on{background:#e3f2fd;color:#1565c0;font-weight:600}"
            + ".menu span{display:block;padding:8px 20px;color:#b0bec5}"
            + ".main{flex:1;padding:24px}"
            + ".card{background:#fff;border-radius:6px;box-shadow:0 1px 3px rgba(0,0,0,.1);padding:20px;margin-bottom:20px}"
            + ".card h2{margin:0 0 14px;font-size:18px}"
            + "form.row{display:flex;flex-wrap:wrap;gap:12px;align-items:flex-end}"
            + "label{display:flex;flex-direction:column;font-size:13px;color:#546e7a;gap:4px}"
            + "input,select{padding:7px 9px;border:1px solid #cfd8dc;border-radius:4px;font-size:14px}"
            + "button,.btn{padding:8px 16px;border:0;border-radius:4px;background:#1e88e5;color:#fff;font-size:14px;cursor:pointer;text-decoration:none}"
            + ".btn.grey{background:#90a4ae}"
            + "table{width:100%;border-collapse:collapse;font-size:14px}"
            + "th,td{text-align:left;padding:8px 10px;border-bottom:1px solid #eceff1}"
            + "th{background:#fafafa;color:#546e7a}"
            + ".msg{padding:10px 14px;border-radius:4px;margin-bottom:16px}"
            + ".ok{background:#e8f5e9;color:#2e7d32}.err{background:#ffebee;color:#c62828}.warn{background:#fff8e1;color:#8d6e00}"
            + ".muted{color:#90a4ae}"
            + "</style></head><body>"
            + "<div class=\"top\">CRM System<small>OSGi version (Apache Felix)</small></div>"
            + "<div class=\"layout\"><nav class=\"menu\">"
            + "<h4>Module 1: Customers and Users</h4>"
            + "<span>Customer Segments</span>"
            + "<span>Duplicate Customers</span>"
            + "<span>Import / Export CSV</span>"
            + "<a class=\"on\" href=\"/audit\">Audit Log</a>"
            + "</nav><main class=\"main\">";
    }

    /** End of every page. */
    static String footer() {
        return "</main></div></body></html>";
    }
}
