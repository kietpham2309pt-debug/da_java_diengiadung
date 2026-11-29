package vn.edu.huit.diengiadung.mang;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import vn.edu.huit.diengiadung.entity.TaiKhoan;
import vn.edu.huit.diengiadung.service.LoiNghiepVu;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class PhienChatSocket implements Runnable {

    private static final Logger NHAT_KY = LoggerFactory.getLogger(PhienChatSocket.class);
    private static final int DO_DAI_TOI_DA = 500;

    private final Socket ketNoi;
    private final MayChuChat mayChu;
    private PrintWriter ghi;
    private String tenLuong;
    private String tenDangNhap;
    private String hoTen;
    private boolean nhanVien;

    public PhienChatSocket(Socket ketNoi, MayChuChat mayChu) {
        this.ketNoi = ketNoi;
        this.mayChu = mayChu;
    }

    @Override
    public void run() {
        tenLuong = Thread.currentThread().getName();
        NHAT_KY.info("[{}] Client {} đã kết nối chat", tenLuong, ketNoi.getRemoteSocketAddress());
        try (Socket s = ketNoi;
             BufferedReader doc = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))) {
            ghi = new PrintWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true);
            gui("THONGBAO|Chào mừng bạn đến phòng chat hỗ trợ Bep Nè, hãy đăng nhập");
            String dong;
            while ((dong = doc.readLine()) != null) {
                if (!xuLyDong(dong)) {
                    break;
                }
            }
        } catch (IOException e) {
            NHAT_KY.info("[{}] Mất kết nối chat: {}", tenLuong, e.getMessage());
        } finally {
            if (daDangNhap()) {
                mayChu.roiPhong(this);
            }
            NHAT_KY.info("[{}] {} đã thoát chat", tenLuong, daDangNhap() ? tenDangNhap : "Client chưa đăng nhập");
        }
    }

    private boolean xuLyDong(String dong) {
        String[] phan = dong.split("\\|", 2);
        String lenh = phan[0].trim().toUpperCase();
        String thamSo = phan.length > 1 ? phan[1] : "";

        if (lenh.equals("THOAT")) {
            gui("TAMBIET|Hẹn gặp lại bạn");
            return false;
        }
        if (!daDangNhap()) {
            if (lenh.equals("DANGNHAP")) {
                dangNhap(thamSo);
            } else if (lenh.equals("DANGNHAPMA")) {
                dangNhapBangMa(thamSo);
            } else {
                gui("LOI|Bạn cần đăng nhập trước khi chat");
            }
            return true;
        }
        switch (lenh) {
            case "GUI":
                guiTin(thamSo);
                break;
            case "TRALOI":
                traLoi(thamSo);
                break;
            case "ONLINE":
                gui("THONGBAO|" + (nhanVien ? mayChu.moTaKhachOnline() : mayChu.moTaNhanVienOnline()));
                break;
            case "DANGNHAP":
                gui("LOI|Bạn đã đăng nhập rồi");
                break;
            default:
                gui("LOI|Không hiểu lệnh " + lenh);
        }
        return true;
    }

    private void dangNhap(String thamSo) {
        String[] phan = thamSo.split("\\|", 2);
        if (phan.length < 2 || phan[0].isBlank()) {
            gui("LOI|Cần gửi theo dạng DANGNHAP|tên đăng nhập|mật khẩu");
            return;
        }
        try {
            vaoPhongVoi(mayChu.kiemTraDangNhap(phan[0].trim(), phan[1]), "chương trình chat");
        } catch (LoiNghiepVu e) {
            gui("LOI|" + e.getMessage());
        }
    }

    private void dangNhapBangMa(String ma) {
        TaiKhoan taiKhoan = mayChu.layTaiKhoanTheoMa(ma);
        if (taiKhoan == null) {
            gui("LOI|Mã đăng nhập không hợp lệ hoặc đã được dùng");
            return;
        }
        vaoPhongVoi(taiKhoan, "website");
    }

    private void vaoPhongVoi(TaiKhoan taiKhoan, String noiDangNhap) {
        tenDangNhap = taiKhoan.getTenDangNhap();
        hoTen = taiKhoan.getHoTen();
        nhanVien = taiKhoan.laQuanTri();
        NHAT_KY.info("[{}] {} đăng nhập chat từ {} với vai trò {}", tenLuong, tenDangNhap, noiDangNhap,
                nhanVien ? "nhân viên" : "khách");
        mayChu.vaoPhong(this);
    }

    private void guiTin(String noiDung) {
        if (nhanVien) {
            gui("LOI|Nhân viên hãy dùng lệnh TRALOI|tên khách|nội dung");
            return;
        }
        String tin = noiDung.trim();
        if (!kiemTraNoiDung(tin)) {
            return;
        }
        NHAT_KY.info("[{}] {} -> cửa hàng: {}", tenLuong, tenDangNhap, tin);
        mayChu.khachGuiTin(this, tin);
    }

    private void traLoi(String thamSo) {
        if (!nhanVien) {
            gui("LOI|Chỉ nhân viên mới dùng được lệnh trả lời");
            return;
        }
        String[] phan = thamSo.split("\\|", 2);
        if (phan.length < 2 || phan[0].isBlank()) {
            gui("LOI|Cần gửi theo dạng TRALOI|tên khách|nội dung");
            return;
        }
        String tenKhach = phan[0].trim();
        String tin = phan[1].trim();
        if (!kiemTraNoiDung(tin)) {
            return;
        }
        if (mayChu.nhanVienTraLoi(this, tenKhach, tin)) {
            NHAT_KY.info("[{}] {} -> {}: {}", tenLuong, tenDangNhap, tenKhach, tin);
        } else {
            gui("LOI|Khách " + tenKhach + " không online, chưa gửi được tin nhắn");
        }
    }

    private boolean kiemTraNoiDung(String tin) {
        if (tin.isEmpty()) {
            gui("LOI|Tin nhắn đang trống");
            return false;
        }
        if (tin.length() > DO_DAI_TOI_DA) {
            gui("LOI|Tin nhắn tối đa " + DO_DAI_TOI_DA + " ký tự");
            return false;
        }
        return true;
    }

    public synchronized void gui(String dong) {
        if (ghi != null) {
            ghi.println(dong);
        }
    }

    public void dongKetNoi() {
        try {
            ketNoi.close();
        } catch (IOException e) {
            NHAT_KY.warn("Lỗi khi đóng kết nối chat: {}", e.getMessage());
        }
    }

    public boolean daDangNhap() {
        return tenDangNhap != null;
    }

    public boolean laNhanVien() {
        return nhanVien;
    }

    public String getTenDangNhap() {
        return tenDangNhap;
    }

    public String getHoTen() {
        return hoTen;
    }
}
