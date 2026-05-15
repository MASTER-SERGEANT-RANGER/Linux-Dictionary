package com.dictionary.app.service;

import com.dictionary.app.model.Definition;
import com.dictionary.app.model.Word;
import com.lowagie.text.*;
import com.lowagie.text.pdf.*;

import java.awt.Color;
import java.io.File;
import java.io.FileOutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Collectors;

/**
 * Exports a word definition as a real PDF using OpenPDF.
 */
public class WordExportService {

    private static final Color TEAL       = new Color(13, 115, 119);
    private static final Color INK        = new Color(26, 24, 20);
    private static final Color INK_2      = new Color(74, 69, 64);
    private static final Color INK_MUTED  = new Color(138, 132, 124);
    private static final Color BORDER     = new Color(221, 216, 206);
    private static final Color WHITE      = Color.WHITE;

    private static final Color C_NOUN    = new Color(29, 111, 164);
    private static final Color C_VERB    = new Color(192, 57, 43);
    private static final Color C_ADJ     = new Color(214, 137, 16);
    private static final Color C_ADV     = new Color(125, 60, 152);
    private static final Color C_OTHER   = new Color(138, 132, 124);

    public void export(Word word, File destination) throws Exception {
        // Ensure .pdf extension
        File pdf = destination.getName().endsWith(".pdf") ? destination
            : new File(destination.getParent(),
                destination.getName().replaceAll("\\.[^.]+$", "") + ".pdf");

        Document doc = new Document(PageSize.A4, 60, 60, 60, 60);
        PdfWriter writer = PdfWriter.getInstance(doc, new FileOutputStream(pdf));
        writer.setPageEvent(new BorderEvent());
        doc.open();

        // ── Header ────────────────────────────────────────────────────────────
        PdfPTable header = new PdfPTable(1);
        header.setWidthPercentage(100);
        header.setSpacingAfter(22);

        PdfPCell hCell = new PdfPCell();
        hCell.setBackgroundColor(TEAL);
        hCell.setBorder(Rectangle.NO_BORDER);
        hCell.setPadding(18);

        Paragraph appTag = new Paragraph("MASTER SERGEANT DICTIONARY",
            new Font(Font.HELVETICA, 8, Font.BOLD, new Color(200, 235, 237)));
        appTag.setSpacingAfter(4);

        Paragraph wordPara = new Paragraph(word.getWord(),
            new Font(Font.HELVETICA, 32, Font.BOLD, WHITE));

        hCell.addElement(appTag);
        hCell.addElement(wordPara);

        if (word.getPronunciation() != null && !word.getPronunciation().isBlank()) {
            Paragraph ipa = new Paragraph(word.getPronunciation(),
                new Font(Font.HELVETICA, 13, Font.ITALIC, new Color(200,235,237)));
            ipa.setSpacingBefore(4);
            hCell.addElement(ipa);
        }
        header.addCell(hCell);
        doc.add(header);

        // ── Definitions ───────────────────────────────────────────────────────
        Map<String, java.util.List<Definition>> grouped = word.getDefinitions().stream()
            .collect(Collectors.groupingBy(Definition::getPartOfSpeech,
                     LinkedHashMap::new, Collectors.toList()));

        for (Map.Entry<String, java.util.List<Definition>> entry : grouped.entrySet()) {
            String pos = entry.getKey();
            java.util.List<Definition> defs = entry.getValue();

            // POS badge
            PdfPTable badge = new PdfPTable(1);
            badge.setWidthPercentage(20);
            badge.setHorizontalAlignment(Element.ALIGN_LEFT);
            badge.setSpacingBefore(14);
            badge.setSpacingAfter(8);
            PdfPCell bc = new PdfPCell(
                new Phrase(pos.toUpperCase(),
                    new Font(Font.HELVETICA, 10, Font.BOLD, WHITE)));
            bc.setBackgroundColor(posColor(pos));
            bc.setBorder(Rectangle.NO_BORDER);
            bc.setPaddingTop(4); bc.setPaddingBottom(4);
            bc.setPaddingLeft(10); bc.setPaddingRight(10);
            bc.setHorizontalAlignment(Element.ALIGN_CENTER);
            badge.addCell(bc);
            doc.add(badge);

            for (int i = 0; i < defs.size(); i++) {
                Definition d = defs.get(i);
                Paragraph p = new Paragraph();
                p.setIndentationLeft(16);
                p.setSpacingBefore(4);
                p.setLeading(17);
                p.add(new Chunk((i+1) + ".  ",
                    new Font(Font.HELVETICA, 11, Font.BOLD, TEAL)));
                p.add(new Chunk(d.getDefinition(),
                    new Font(Font.HELVETICA, 11, Font.NORMAL, INK)));
                doc.add(p);
                if (d.hasExample()) {
                    Paragraph ex = new Paragraph("→  " + d.getExample(),
                        new Font(Font.HELVETICA, 10, Font.ITALIC, INK_MUTED));
                    ex.setIndentationLeft(32);
                    ex.setSpacingBefore(2);
                    doc.add(ex);
                }
            }
        }

        // ── Synonyms ──────────────────────────────────────────────────────────
        if (!word.getSynonyms().isEmpty()) {
            addDivider(doc);
            Paragraph st = new Paragraph("SYNONYMS",
                new Font(Font.HELVETICA, 9, Font.BOLD, INK_MUTED));
            st.setSpacingBefore(12); st.setSpacingAfter(6);
            doc.add(st);
            doc.add(new Paragraph(String.join("  ·  ", word.getSynonyms()),
                new Font(Font.HELVETICA, 10, Font.NORMAL, TEAL)));
        }

        // ── Etymology ─────────────────────────────────────────────────────────
        if (word.getEtymology() != null && !word.getEtymology().isBlank()) {
            addDivider(doc);
            Paragraph et = new Paragraph("ETYMOLOGY",
                new Font(Font.HELVETICA, 9, Font.BOLD, INK_MUTED));
            et.setSpacingBefore(12); et.setSpacingAfter(6);
            doc.add(et);
            Paragraph ety = new Paragraph(word.getEtymology(),
                new Font(Font.HELVETICA, 10, Font.ITALIC, INK_MUTED));
            ety.setLeading(15);
            doc.add(ety);
        }

        // ── Footer ────────────────────────────────────────────────────────────
        addDivider(doc);
        String date = LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM d, yyyy"));
        Paragraph footer = new Paragraph(
            "Exported from Master Sergeant Dictionary  ·  " + date,
            new Font(Font.HELVETICA, 8, Font.NORMAL, INK_MUTED));
        footer.setAlignment(Element.ALIGN_CENTER);
        footer.setSpacingBefore(10);
        doc.add(footer);

        doc.close();

        // Open the PDF
        try { new ProcessBuilder("xdg-open", pdf.getAbsolutePath()).start(); }
        catch (Exception ignored) {}
    }

    private void addDivider(Document doc) throws DocumentException {
        PdfPTable t = new PdfPTable(1);
        t.setWidthPercentage(100);
        t.setSpacingBefore(12);
        PdfPCell c = new PdfPCell();
        c.setBorder(Rectangle.TOP);
        c.setBorderColor(BORDER);
        c.setPadding(0);
        t.addCell(c);
        doc.add(t);
    }

    private Color posColor(String pos) {
        return switch (pos.toLowerCase()) {
            case "noun"      -> C_NOUN;
            case "verb"      -> C_VERB;
            case "adjective" -> C_ADJ;
            case "adverb"    -> C_ADV;
            default          -> C_OTHER;
        };
    }

    private static class BorderEvent extends PdfPageEventHelper {
        @Override public void onEndPage(PdfWriter w, Document d) {
            PdfContentByte cb = w.getDirectContent();
            cb.setColorStroke(new Color(13, 115, 119, 40));
            cb.setLineWidth(0.8f);
            cb.rectangle(28, 28, d.getPageSize().getWidth()-56, d.getPageSize().getHeight()-56);
            cb.stroke();
        }
    }
}
