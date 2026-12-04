package com.qlsv.util;

import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ExcelRoundTripTest {

    @TempDir
    Path tempDir;

    @Test
    void sampleTemplateImportAndExportRoundTripPreserveExactScores() throws Exception {
        File templateFile = tempDir.resolve("template.xlsx").toFile();
        ExcelImporter.createSampleTemplate(templateFile);
        assertTrue(templateFile.exists());

        List<StudentData> importedFromTemplate = ExcelImporter.importStudentsFromExcel(templateFile);
        assertEquals(4, importedFromTemplate.size());
        assertEquals("SV251", importedFromTemplate.get(0).getStudentId());
        assertEquals(9.0, importedFromTemplate.get(0).getScoreMath(), 0.001);
        assertEquals(8.5, importedFromTemplate.get(0).getScoreLiterature(), 0.001);
        assertEquals(9.2, importedFromTemplate.get(0).getScoreEnglish(), 0.001);

        List<StudentResult> exportedInput = List.of(
                new StudentResult("SV001", "Nguyễn Văn An", 9.0, 8.0, 7.0),
                new StudentResult("SV002", "Trần Thị Bình", 8.5, 9.5, 8.0)
        );

        File exportedFile = tempDir.resolve("exported_12cols.xlsx").toFile();
        ExcelExporter.exportStudentsToExcel(exportedInput, exportedFile);
        assertTrue(exportedFile.exists());

        // Regression guard: exporting includes Column D "Lớp", so re-importing must map Toán/Văn/Anh by header!
        List<StudentData> reimported = ExcelImporter.importStudentsFromExcel(exportedFile);
        assertEquals(2, reimported.size());
        assertEquals("SV001", reimported.get(0).getStudentId());
        assertEquals(9.0, reimported.get(0).getScoreMath(), 0.001);
        assertEquals(8.0, reimported.get(0).getScoreLiterature(), 0.001);
        assertEquals(7.0, reimported.get(0).getScoreEnglish(), 0.001);

        assertEquals("SV002", reimported.get(1).getStudentId());
        assertEquals(8.5, reimported.get(1).getScoreMath(), 0.001);
        assertEquals(9.5, reimported.get(1).getScoreLiterature(), 0.001);
        assertEquals(8.0, reimported.get(1).getScoreEnglish(), 0.001);
    }
}
