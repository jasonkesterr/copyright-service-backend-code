package com.copyrightsuk.copyright.shared.utility;

import java.io.*;
import java.util.List;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;

public final class PdfDocuments {
  private PdfDocuments() {}

  public static byte[] create(String title, List<String> lines) {
    try (var doc = new PDDocument();
        var result = new ByteArrayOutputStream()) {
      doc.getDocumentInformation().setTitle(title);
      doc.getDocumentInformation().setProducer("Copyrights UK REST API Service");
      var font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
      PDPageContentStream stream = null;
      float y = 0;
      var all = new java.util.ArrayList<String>();
      all.add(title);
      all.add("");
      all.addAll(lines);
      for (String value : all) {
        String line = value.replaceAll("[^ -~]", "?");
        for (int offset = 0; offset < Math.max(1, line.length()); offset += 90) {
          if (stream == null || y < 60) {
            if (stream != null) stream.close();
            var page = new PDPage();
            doc.addPage(page);
            stream = new PDPageContentStream(doc, page);
            y = 730;
          }
          stream.beginText();
          stream.setFont(font, 11);
          stream.newLineAtOffset(45, y);
          stream.showText(line.substring(offset, Math.min(offset + 90, line.length())));
          stream.endText();
          y -= 17;
        }
      }
      if (stream != null) stream.close();
      doc.save(result);
      return result.toByteArray();
    } catch (IOException e) {
      throw new IllegalStateException("PDF generation failed", e);
    }
  }
}
