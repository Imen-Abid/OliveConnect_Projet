import { Injectable } from '@angular/core';

@Injectable({
  providedIn: 'root',
})
export class ExportService {
  downloadCsv(filename: string, headers: string[], rows: (string | number | boolean | null | undefined)[][]): void {
    const escapeCell = (val: string | number | boolean | null | undefined): string => {
      const s = val == null ? '' : String(val);
      return `"${s.replace(/"/g, '""')}"`;
    };
    const lines = [
      headers.map(escapeCell).join(';'),
      ...rows.map((r) => r.map(escapeCell).join(';')),
    ];
    const bom = '\uFEFF';
    const blob = new Blob([bom + lines.join('\r\n')], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename.endsWith('.csv') ? filename : `${filename}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  }

  printPdfDocument(title: string, subtitle: string, sectionsHtml: string): void {
    const win = window.open('', '_blank', 'width=900,height=700');
    if (!win) return;

    const safeTitle = this.escapeHtml(title);
    const safeSub = this.escapeHtml(subtitle);
    const generatedAt = new Date().toLocaleString('fr-FR');

    win.document.write(`<!doctype html>
<html lang="fr">
<head>
  <meta charset="utf-8" />
  <title>${safeTitle} — OliveConnect</title>
  <style>
    body { font-family: system-ui, -apple-system, Segoe UI, Roboto, Arial, sans-serif; color: #162418; margin: 32px; }
    .header { display: flex; justify-content: space-between; align-items: flex-start; border-bottom: 2px solid #4e8c28; padding-bottom: 14px; margin-bottom: 22px; }
    .brand { font-size: 13px; font-weight: 700; color: #4e8c28; text-transform: uppercase; letter-spacing: 0.06em; }
    h1 { margin: 4px 0 4px; font-size: 22px; }
    .sub { color: #4b5d4e; font-size: 13px; }
    .meta { text-align: right; font-size: 12px; color: #5b6d5e; }
    .grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; margin-bottom: 18px; }
    .box { border: 1px solid #d5e2d7; border-radius: 10px; padding: 12px 14px; background: #f8fbf8; }
    .box strong { display: block; font-size: 11px; color: #5b6d5e; text-transform: uppercase; margin-bottom: 4px; }
    .box span { font-size: 15px; font-weight: 700; }
    table { width: 100%; border-collapse: collapse; margin-top: 10px; font-size: 13px; }
    th, td { border: 1px solid #d5e2d7; padding: 8px 10px; text-align: left; }
    th { background: #edf5ee; font-weight: 700; }
    h2 { font-size: 15px; margin: 18px 0 8px; color: #2b4d18; }
    .footer { margin-top: 28px; padding-top: 12px; border-top: 1px solid #d5e2d7; font-size: 11px; color: #6a7b6d; display: flex; justify-content: space-between; }
    @media print { body { margin: 18px; } }
  </style>
</head>
<body>
  <div class="header">
    <div>
      <div class="brand">OliveConnect · Coopérative Oléicole de Sfax</div>
      <h1>${safeTitle}</h1>
      <div class="sub">${safeSub}</div>
    </div>
    <div class="meta">Édité le ${this.escapeHtml(generatedAt)}</div>
  </div>
  ${sectionsHtml}
  <div class="footer">
    <span>Document généré depuis OliveConnect</span>
    <span>Coopérative Oléicole de Sfax</span>
  </div>
  <script>window.onload = () => { window.print(); };</script>
</body>
</html>`);
    win.document.close();
  }

  escapeHtml(val: unknown): string {
    return String(val ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }
}
