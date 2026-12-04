package com.qlsv;

import com.qlsv.model.CourseGrade;
import com.qlsv.model.StudentData;
import com.qlsv.model.StudentResult;
import com.qlsv.util.InputValidator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class StudentCalculationAndValidationTest {

    @Test
    void topic12AverageMustBeEqualMeanNotWeighted() {
        // 9.0, 8.0, 7.0 -> (9 + 8 + 7) / 3 = 8.00 (old buggy weighted 10/20/70 gave 7.40)
        StudentResult res = new StudentResult("SV010", "Lê Quốc Anh", 9.0, 8.0, 7.0);
        assertEquals(8.00, res.getAverageScore(), 0.001);
        assertEquals("Giỏi", res.getAcademicRank());
        assertEquals(9.0, res.getScoreMath(), 0.001);
        assertEquals(8.0, res.getScoreLiterature(), 0.001);
        assertEquals(7.0, res.getScoreEnglish(), 0.001);

        // Rounding half-up/hundredths: (8 + 7.5 + 9) / 3 = 8.17
        assertEquals(8.17, StudentResult.calculateAverageScore(8.0, 7.5, 9.0), 0.001);
    }

    @Test
    void creditCourseWeightedFormulaRemainsIsolatedOnCourseGrade() {
        CourseGrade grade = new CourseGrade("INT1339", "Lập trình mạng", 3, 9.0, 8.0, 7.0);
        assertEquals(7.40, grade.getTotalScore(), 0.001);
        assertEquals("B", grade.getLetterGrade());
        assertEquals(3.0, grade.getGpa4(), 0.001);
    }

    @Test
    void twoScoreCourseGradeUses30ProcessWithoutFalseAttendanceBan() {
        // 5-arg constructor (process = 4.5, exam = 9.0) must compute 0.3 * 4.5 + 0.7 * 9.0 = 7.65 ("B"), NOT ban for CC < 5.0
        CourseGrade grade = new CourseGrade("INT1339", "Lập trình mạng", 3, 4.5, 9.0);
        assertEquals(7.65, grade.getTotalScore(), 0.001);
        assertEquals("B", grade.getLetterGrade());
        assertEquals(3.0, grade.getGpa4(), 0.001);
        assertEquals(4.5, grade.getScoreProcess(), 0.001);
        assertTrue(grade.isPassed());
    }

    @Test
    void validatorHandlesVietnameseCommaAndRejectsInvalidScores() {
        StudentData raw = new StudentData("  sv099 ", "  trần   thị   lan  ", 8.5, 9.0, 7.5);
        StudentData normalized = InputValidator.validateAndNormalizeStudentData(raw);
        assertEquals("SV099", normalized.getStudentId());
        assertEquals("trần thị lan", normalized.getFullName());

        assertEquals(9.25, InputValidator.parseAndValidateScore("9,25", "Điểm Toán"), 0.001);
        assertThrows(IllegalArgumentException.class, () -> InputValidator.parseAndValidateScore("-0.1", "Điểm Toán"));
        assertThrows(IllegalArgumentException.class, () -> InputValidator.parseAndValidateScore("10.1", "Điểm Toán"));
        assertThrows(IllegalArgumentException.class, () -> InputValidator.validateScoreValue(Double.NaN, "Điểm Văn"));
    }
}
