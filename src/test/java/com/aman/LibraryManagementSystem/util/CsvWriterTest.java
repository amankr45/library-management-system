package com.aman.LibraryManagementSystem.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.StringWriter;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CsvWriterTest {

    @Test
    void shouldLeavePlainFieldsUnquoted() {
        assertThat(CsvWriter.formatField("Clean Code")).isEqualTo("Clean Code");
        assertThat(CsvWriter.formatField("9780132350884")).isEqualTo("9780132350884");
        assertThat(CsvWriter.formatField("9780132350884-001")).isEqualTo("9780132350884-001");
    }

    @Test
    void shouldHandleNullAndEmptyFields() {
        assertThat(CsvWriter.formatField(null)).isEmpty();
        assertThat(CsvWriter.formatField("")).isEmpty();
        assertThat(CsvWriter.formatRow(Arrays.asList("Title", null, "", "AVAILABLE")))
                .isEqualTo("Title,,,AVAILABLE");
    }

    @Test
    void shouldQuoteFieldsContainingCommas() {
        assertThat(CsvWriter.formatField("Erich Gamma, Richard Helm"))
                .isEqualTo("\"Erich Gamma, Richard Helm\"");
    }

    @Test
    void shouldQuoteAndDoubleEmbeddedQuotes() {
        assertThat(CsvWriter.formatField("The \"Pragmatic\" Programmer"))
                .isEqualTo("\"The \"\"Pragmatic\"\" Programmer\"");
    }

    @Test
    void shouldQuoteFieldsContainingNewlinesAndCarriageReturns() {
        assertThat(CsvWriter.formatField("Line 1\nLine 2")).isEqualTo("\"Line 1\nLine 2\"");
        assertThat(CsvWriter.formatField("Line 1\r\nLine 2")).isEqualTo("\"Line 1\r\nLine 2\"");
    }

    @ParameterizedTest
    @CsvSource({
        "'=SUM(A1:A2)', '''=SUM(A1:A2)'",
        "'+1+2', '''+1+2'",
        "'-1-2', '''-1-2'",
        "'@cmd', '''@cmd'"
    })
    void shouldNeutralizeFormulaInjectionPrefixes(String input, String expected) {
        assertThat(CsvWriter.formatField(input)).isEqualTo(expected);
    }

    @Test
    void shouldNeutralizeTabAndCarriageReturnFormulaPrefixes() {
        assertThat(CsvWriter.formatField("\t=1+1")).isEqualTo("'\t=1+1");
        assertThat(CsvWriter.formatField("\r=1+1")).isEqualTo("\"'\r=1+1\"");
    }

    @Test
    void shouldNeutralizeFormulaAndQuoteWhenFieldAlsoContainsCommaOrQuote() {
        assertThat(CsvWriter.formatField("=HYPERLINK(\"http://evil\", \"click\")"))
                .isEqualTo("\"'=HYPERLINK(\"\"http://evil\"\", \"\"click\"\")\"");
    }

    @Test
    void shouldWriteRfc4180RowsWithCrlfLineEndings() throws IOException {
        StringWriter writer = new StringWriter();
        CsvWriter.writeRow(writer, "title", "author", "barcode");
        CsvWriter.writeRow(writer, "Design Patterns", "Erich Gamma, Richard Helm", null);

        assertThat(writer.toString())
                .isEqualTo(
                        "title,author,barcode\r\nDesign Patterns,\"Erich Gamma, Richard Helm\",\r\n");
    }
}
