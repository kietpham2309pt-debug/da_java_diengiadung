package vn.edu.huit.diengiadung.mang;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.edu.huit.diengiadung.entity.TaiKhoan;
import vn.edu.huit.diengiadung.service.LoiNghiepVu;
import vn.edu.huit.diengiadung.service.TaiKhoanService;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

class MayChuChatTest {

    private MayChuChat mayChuChat;

    @BeforeEach
    void chuanBi() {
        TaiKhoanService taiKhoanService = mock(TaiKhoanService.class);
        doThrow(new LoiNghiepVu("Sai tên đăng nhập hoặc mật khẩu"))
                .when(taiKhoanService).dangNhap(anyString(), anyString());
        doReturn(taoTaiKhoan("admin", "Quản trị viên", "ADMIN")).when(taiKhoanService).dangNhap("admin", "admin123");
        doReturn(taoTaiKhoan("khach1", "Nguyễn Văn Khách", "KHACHHANG")).when(taiKhoanService).dangNhap("khach1", "khach123");
        doReturn(taoTaiKhoan("kh101", "Trần Thị Hai", "KHACHHANG")).when(taiKhoanService).dangNhap("kh101", "khach123");
        mayChuChat = new MayChuChat(taiKhoanService, 0);
        mayChuChat.start();
    }

    @AfterEach
    void donDep() {
        mayChuChat.stop();
    }

    @Test
    void khachNhanTinVaNhanVienTraLoi() throws Exception {
        try (KetNoiThu nhanVien = new KetNoiThu(mayChuChat.getCong());
             KetNoiThu khach = new KetNoiThu(mayChuChat.getCong())) {
            assertTrue(nhanVien.gui("DANGNHAP|admin|admin123").startsWith("OK|Quản trị viên|NHANVIEN"));
            assertTrue(khach.gui("DANGNHAP|khach1|khach123").startsWith("OK|Nguyễn Văn Khách|KHACH"));
            assertTrue(nhanVien.docDenKhi("THONGBAO|Khách Nguyễn Văn Khách").contains("vừa vào phòng chat"));

            khach.guiKhongCho("GUI|Bếp từ Bosch còn hàng không ạ?");
            String tinNhanVienNhan = nhanVien.docDenKhi("TIN|");
            assertTrue(tinNhanVienNhan.startsWith("TIN|khach1|Nguyễn Văn Khách|"));
            assertTrue(tinNhanVienNhan.endsWith("|Bếp từ Bosch còn hàng không ạ?"));

            nhanVien.guiKhongCho("TRALOI|khach1|Dạ còn hàng anh nhé");
            String tinKhachNhan = khach.docDenKhi("TIN|");
            assertTrue(tinKhachNhan.startsWith("TIN|admin|Quản trị viên|"));
            assertTrue(tinKhachNhan.endsWith("|Dạ còn hàng anh nhé"));
        }
    }

    @Test
    void tinNhanLucChuaCoNhanVienDuocChuyenKhiNhanVienVao() throws Exception {
        try (KetNoiThu khach = new KetNoiThu(mayChuChat.getCong())) {
            khach.gui("DANGNHAP|kh101|khach123");
            assertTrue(khach.docDenKhi("THONGBAO|").contains("chưa có nhân viên trực"));
            khach.guiKhongCho("GUI|Shop ơi cho em hỏi giá lò nướng");
            assertTrue(khach.docDenKhi("THONGBAO|").contains("đã được lưu lại"));

            try (KetNoiThu nhanVien = new KetNoiThu(mayChuChat.getCong())) {
                nhanVien.gui("DANGNHAP|admin|admin123");
                assertTrue(nhanVien.docDenKhi("THONGBAO|Khách đang online").contains("kh101 (Trần Thị Hai)"));
                assertTrue(nhanVien.docDenKhi("TIN|").endsWith("|Shop ơi cho em hỏi giá lò nướng"));
                assertTrue(khach.docDenKhi("THONGBAO|").contains("Nhân viên Quản trị viên đang trực tuyến"));
            }
        }
    }

    @Test
    void baoLoiKhiChuaDangNhapSaiMatKhauHoacKhachKhongOnline() throws Exception {
        try (KetNoiThu client = new KetNoiThu(mayChuChat.getCong())) {
            assertTrue(client.gui("GUI|xin chào").startsWith("LOI|Bạn cần đăng nhập"));
            assertEquals("LOI|Sai tên đăng nhập hoặc mật khẩu", client.gui("DANGNHAP|admin|saimatkhau"));
            client.gui("DANGNHAP|admin|admin123");
            client.docDenKhi("THONGBAO|");
            assertTrue(client.gui("TRALOI|khach9|alo").startsWith("LOI|Khách khach9 không online"));
            assertTrue(client.gui("TRALOI|khach9|").startsWith("LOI|Tin nhắn đang trống"));
            assertEquals("TAMBIET|Hẹn gặp lại bạn", client.gui("THOAT"));
        }
    }

    @Test
    void khachRoiPhongThiNhanVienDuocBao() throws Exception {
        try (KetNoiThu nhanVien = new KetNoiThu(mayChuChat.getCong())) {
            nhanVien.gui("DANGNHAP|admin|admin123");
            try (KetNoiThu khach = new KetNoiThu(mayChuChat.getCong())) {
                khach.gui("DANGNHAP|khach1|khach123");
                nhanVien.docDenKhi("THONGBAO|Khách Nguyễn Văn Khách");
                assertEquals("TAMBIET|Hẹn gặp lại bạn", khach.docDenKhi("TAMBIET|", "THOAT"));
            }
            assertTrue(nhanVien.docDenKhi("THONGBAO|Khách Nguyễn Văn Khách").contains("đã rời phòng chat"));
        }
    }

    @Test
    void websiteDangNhapBangMaVaNhanTinVoiNhanVien() throws Exception {
        try (KetNoiThu nhanVien = new KetNoiThu(mayChuChat.getCong())) {
            nhanVien.gui("DANGNHAP|admin|admin123");
            String ma = mayChuChat.taoMaDangNhap(taoTaiKhoan("khach1", "Nguyễn Văn Khách", "KHACHHANG"));
            KetNoiChatWeb web = new KetNoiChatWeb(mayChuChat.getCong(), ma, "khach1", false);
            try {
                assertTrue(nhanVien.docDenKhi("THONGBAO|Khách Nguyễn Văn Khách").contains("vừa vào phòng chat"));
                web.guiTin("Cho em hỏi lò nướng Bosch");
                assertTrue(nhanVien.docDenKhi("TIN|khach1|").endsWith("|Cho em hỏi lò nướng Bosch"));

                nhanVien.guiKhongCho("TRALOI|khach1|Dạ còn hàng ạ");
                assertTrue(choDongCuaWeb(web, "TIN|admin|").endsWith("|Dạ còn hàng ạ"));
                assertTrue(choDongCuaWeb(web, "TOI|").endsWith("|Cho em hỏi lò nướng Bosch"));
            } finally {
                web.dong();
            }
            assertTrue(nhanVien.docDenKhi("THONGBAO|Khách Nguyễn Văn Khách").contains("đã rời phòng chat"));
        }
    }

    @Test
    void maDangNhapCuaWebsiteChiDungDuocMotLan() throws Exception {
        String ma = mayChuChat.taoMaDangNhap(taoTaiKhoan("khach1", "Nguyễn Văn Khách", "KHACHHANG"));
        new KetNoiChatWeb(mayChuChat.getCong(), ma, "khach1", false).dong();
        IOException loi = assertThrows(IOException.class,
                () -> new KetNoiChatWeb(mayChuChat.getCong(), ma, "khach1", false));
        assertTrue(loi.getMessage().contains("không hợp lệ"));
    }

    private static String choDongCuaWeb(KetNoiChatWeb web, String batDau) throws InterruptedException {
        for (int lan = 0; lan < 50; lan++) {
            for (String dong : web.layTinTu(0).dong()) {
                if (dong.startsWith(batDau)) {
                    return dong;
                }
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Website không nhận được dòng bắt đầu bằng " + batDau);
    }

    private static TaiKhoan taoTaiKhoan(String tenDangNhap, String hoTen, String vaiTro) {
        TaiKhoan taiKhoan = new TaiKhoan();
        taiKhoan.setTenDangNhap(tenDangNhap);
        taiKhoan.setHoTen(hoTen);
        taiKhoan.setVaiTro(vaiTro);
        taiKhoan.setHoatDong(true);
        return taiKhoan;
    }

    private static class KetNoiThu implements AutoCloseable {

        private final Socket socket;
        private final BufferedReader doc;
        private final PrintWriter ghi;

        KetNoiThu(int cong) throws IOException {
            socket = new Socket("localhost", cong);
            socket.setSoTimeout(5000);
            doc = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            ghi = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            String chao = doc.readLine();
            assertTrue(chao.startsWith("THONGBAO|Chào mừng"));
        }

        String gui(String lenh) throws IOException {
            guiKhongCho(lenh);
            return doc.readLine();
        }

        void guiKhongCho(String lenh) {
            ghi.println(lenh);
        }

        String docDenKhi(String batDau) throws IOException {
            String dong;
            while ((dong = doc.readLine()) != null) {
                if (dong.startsWith(batDau)) {
                    return dong;
                }
            }
            throw new IOException("Không nhận được dòng bắt đầu bằng " + batDau);
        }

        String docDenKhi(String batDau, String lenhGuiTruoc) throws IOException {
            guiKhongCho(lenhGuiTruoc);
            return docDenKhi(batDau);
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }
}
