package com.qlsv.model;

import java.io.Serializable;

/**
 * ============================================================================
 * FILE: StudentResult.java
 * NGƯỜI PHỤ TRÁCH: Cao Thành Long (MSSV: N24DTCN050) - Thành viên
 * ============================================================================
 * Kết quả sinh viên sau khi Server giải mã dữ liệu từ SQL và tính Điểm trung bình
 * theo Đề tài 12: DiemTB = (Toán + Văn + Tiếng Anh) / 3.0.
 * (Quy chế tín chỉ 10% CC + 20% GK + 70% CK áp dụng riêng cho CourseGrade / BangDiem).
 * ============================================================================
 */
public class StudentResult implements Serializable {
    private static final long serialVersionUID = 1L;

    private String studentId;
    private String fullName;
    private String className = "D21CQCN01-N";
    private String dateOfBirth = "2003-01-01";
    private String gender = "Nam";
    private String email = "";
    private String academicRank = "Chưa xếp loại";
    private double averageScore;
    private double scoreMath = 0.0;
    private double scoreLiterature = 0.0;
    private double scoreEnglish = 0.0;

    public StudentResult() {
    }

    public StudentResult(String studentId, String fullName, double averageScore) {
        this.studentId = studentId;
        this.fullName = fullName;
        this.averageScore = averageScore;
        this.scoreMath = averageScore;
        this.scoreLiterature = averageScore;
        this.scoreEnglish = averageScore;
        this.academicRank = calculateRank(averageScore);
    }

    public StudentResult(String studentId, String fullName, double scoreMath, double scoreLiterature, double scoreEnglish) {
        this.studentId = studentId;
        this.fullName = fullName;
        this.scoreMath = scoreMath;
        this.scoreLiterature = scoreLiterature;
        this.scoreEnglish = scoreEnglish;
        this.averageScore = calculateAverageScore(scoreMath, scoreLiterature, scoreEnglish);
        this.academicRank = calculateRank(this.averageScore);
    }

    public StudentResult(String studentId, String fullName, String className, String dateOfBirth, String gender,
                         String email, double averageScore, String academicRank) {
        this.studentId = studentId;
        this.fullName = fullName;
        this.className = className;
        this.dateOfBirth = dateOfBirth;
        this.gender = gender;
        this.email = email;
        this.averageScore = averageScore;
        this.scoreMath = averageScore;
        this.scoreLiterature = averageScore;
        this.scoreEnglish = averageScore;
        this.academicRank = (academicRank != null && !academicRank.isEmpty()) ? academicRank : calculateRank(averageScore);
    }

    /**
     * Tính Điểm trung bình chuẩn Đề tài 12: trung bình cộng 3 môn Toán, Văn, Tiếng Anh.
     */
    public static double calculateAverageScore(double math, double literature, double english) {
        double raw = (math + literature + english) / 3.0;
        return Math.round(raw * 100.0) / 100.0;
    }

    /**
     * Công thức trọng số học phần tín chỉ (10% CC + 20% GK + 70% CK) dùng cho CourseGrade / BangDiem.
     */
    public static double calculateWeightedScore(double cc, double gk, double ck) {
        double raw = cc * 0.10 + gk * 0.20 + ck * 0.70;
        return Math.round(raw * 100.0) / 100.0;
    }

    public static String calculateRank(double gpa) {
        if (gpa >= 9.0) return "Xuất sắc";
        if (gpa >= 8.0) return "Giỏi";
        if (gpa >= 6.5) return "Khá";
        if (gpa >= 5.0) return "Trung bình";
        return "Yếu";
    }

    public boolean isScholarshipEligible() {
        return getGpa4() >= 3.2 && scoreMath >= 7.0 && scoreLiterature >= 7.0 && scoreEnglish >= 7.0;
    }

    public String getScholarshipTier() {
        if (!isScholarshipEligible()) return "Không đạt";
        if (getGpa4() >= 3.6 && averageScore >= 9.0) {
            return "Học bổng Xuất sắc (120% học phí)";
        }
        return "Học bổng Giỏi (100% học phí)";
    }

    public String getStudentId() {
        return studentId;
    }

    public void setStudentId(String studentId) {
        this.studentId = studentId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getClassName() {
        return className;
    }

    public void setClassName(String className) {
        this.className = className;
    }

    public String getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(String dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAcademicRank() {
        return calculateRank(averageScore);
    }

    public String getId() {
        return studentId;
    }

    public String getName() {
        return fullName;
    }

    public double getGpa4() {
        double s = averageScore;
        if (s >= 9.0) return 4.0;
        if (s >= 8.5) return 3.7;
        if (s >= 8.0) return 3.5;
        if (s >= 7.0) return 3.0;
        if (s >= 6.5) return 2.5;
        if (s >= 5.5) return 2.0;
        if (s >= 5.0) return 1.5;
        if (s >= 4.0) return 1.0;
        return 0.0;
    }

    public String getLetterGrade() {
        double s = averageScore;
        if (s >= 9.0) return "A+";
        if (s >= 8.5) return "A";
        if (s >= 8.0) return "B+";
        if (s >= 7.0) return "B";
        if (s >= 6.5) return "C+";
        if (s >= 5.5) return "C";
        if (s >= 5.0) return "D+";
        if (s >= 4.0) return "D";
        return "F";
    }

    public String getAcademicRankCredit() {
        return calculateRank(averageScore);
    }

    public String getAcademicStatus() {
        double gpa4 = getGpa4();
        if (averageScore < 4.0 || gpa4 < 1.2) {
            return "Cảnh báo Mức 2";
        }
        if (gpa4 < 2.0) {
            return "Cảnh báo Mức 1";
        }
        if (isScholarshipEligible()) {
            return "Đạt Học Bổng KKHT";
        }
        return "Đạt (Bình thường)";
    }

    public void setAcademicRank(String academicRank) {
        this.academicRank = academicRank;
    }

    public double getAverageScore() {
        return averageScore;
    }

    public void setAverageScore(double averageScore) {
        this.averageScore = averageScore;
    }

    public double getScoreMath() {
        return scoreMath;
    }

    public void setScoreMath(double scoreMath) {
        this.scoreMath = scoreMath;
    }

    public double getScoreLiterature() {
        return scoreLiterature;
    }

    public void setScoreLiterature(double scoreLiterature) {
        this.scoreLiterature = scoreLiterature;
    }

    public double getScoreEnglish() {
        return scoreEnglish;
    }

    public void setScoreEnglish(double scoreEnglish) {
        this.scoreEnglish = scoreEnglish;
    }

    @Override
    public String toString() {
        return "StudentResult{" +
                "studentId='" + studentId + '\'' +
                ", fullName='" + fullName + '\'' +
                ", math=" + scoreMath +
                ", literature=" + scoreLiterature +
                ", english=" + scoreEnglish +
                ", averageScore=" + averageScore +
                ", academicRank='" + getAcademicRank() + '\'' +
                '}';
    }
}
