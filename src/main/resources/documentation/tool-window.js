function appendCellContent(target, source) {
    for (const node of source.childNodes) {
        target.append(node.cloneNode(true));
    }
}

function buildCompactTables(table) {
    const [header, ...records] = table.rows;
    if (!header || header.cells.length < 2 || records.length === 0) {
        return null;
    }

    const headers = Array.from(header.cells);
    const rows = [header, ...records];
    if (headers.some(cell => cell.tagName !== "TH") ||
        rows.some(row => row.cells.length !== headers.length ||
            Array.from(row.cells).some(cell => cell.colSpan !== 1 || cell.rowSpan !== 1))) {
        return null;
    }

    const compact = document.createElement("div");
    compact.className = "table-compact";

    for (const [index, record] of records.entries()) {
        const card = document.createElement("table");
        if (index === 0 && table.caption) {
            card.caption = table.caption.cloneNode(true);
        }
        for (const [column, headerCell] of headers.entries()) {
            const pair = card.insertRow();
            const label = document.createElement("th");
            label.scope = "row";
            appendCellContent(label, headerCell);
            pair.append(label);
            appendCellContent(pair.insertCell(), record.cells[column]);
        }
        compact.append(card);
    }
    return compact;
}

// Prepare both layouts once. CSS switches between them as the panel is resized.
for (const table of Array.from(document.querySelectorAll("table")).reverse()) {
    const compact = buildCompactTables(table);
    const layout = document.createElement("div");
    layout.className = "table-layout";
    const scroll = document.createElement("div");
    scroll.className = "table-scroll";
    if (table.id) {
        layout.id = table.id;
        table.removeAttribute("id");
    }
    table.before(layout);
    scroll.append(table);
    layout.append(scroll);
    if (compact) {
        layout.append(compact);
    }
}

document.addEventListener("click", event => {
    const link = event.target.closest("a[href]");
    if (!link) return;

    const href = link.getAttribute("href");
    if (href.startsWith("#") && document.getElementById(href.slice(1))) return;

    event.preventDefault();
    openDocumentationLink(href);
});
