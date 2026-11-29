package vn.edu.huit.diengiadung.mang;

import jakarta.servlet.http.HttpSessionBindingEvent;
import jakarta.servlet.http.HttpSessionBindingListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class KetNoiChatWeb implements HttpSessionBindingListener {

    private static final Logger NHAT_KY = LoggerFactory.getLogger(KetNoiChatWeb.class);
    private static final DateTimeFormatter GIO = DateTimeFormatter.ofPattern("HH:mm");
    private static final int SO_DONG_TOI_DA = 500;

    public record TinMoi(int tiepTheo, List<String> dong) {
    }

    private final Socket socket;
    private final PrintWriter ghi;
    private final String tenDangNhap;
    private final boolean nhanVien;
    private final List<String> lichSu = new ArrayList<>();
    private int soDongDaBo = 0;
    private volatile boolean dangKetNoi = true;

    public KetNoiChatWeb(int cong, String maDangNhap, String tenDangNhap, boolean nhanVien) throws IOException {
        this.tenDangNhap = tenDangNhap;
        this.nhanVien = nhanVien;
        socket = new Socket("localhost", cong);
        socket.setSoTimeout(5000);
        BufferedReader doc = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        ghi = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        doc.readLine();
        ghi.println("DANGNHAPMA|" + maDangNhap);
        String traLoi = doc.readLine();
        if (traLoi == null || !traLoi.startsWith("OK|")) {
            socket.close();
            if (traLoi != null && traLoi.startsWith("LOI|")) {
                throw new IOException(traLoi.substring(4));
            }
            throw new IOException("Máy chủ chat không trả lời");
        }
        socket.setSoTimeout(0);
        Thread luongNhan = new Thread(() -> nhanTin(doc), "chat-web-nhan");
        luongNhan.setDaemon(true);
        luongNhan.start();
    }

    private void nhanTin(BufferedReader doc) {
        try {
            String dong;
            while ((dong = doc.readLine()) != null) {
                if (!dong.startsWith("TAMBIET")) {
                    themDong(dong);
                }
            }
        } catch (IOException e) {
            if (dangKetNoi) {
                NHAT_KY.warn("Cầu nối chat của website mất kết nối: {}", e.getMessage());
            }
        }
        if (dangKetNoi) {
            dangKetNoi = false;
            themDong("LOI|Mất kết nối với máy chủ chat, hãy đóng rồi mở lại khung chat");
        }
    }

    public void guiTin(String noiDung) {
        ghi.println("GUI|" + noiDung);
        themDong("TOI||Bạn|" + LocalTime.now().format(GIO) + "|" + noiDung);
    }

    public void traLoi(String tenKhach, String noiDung) {
        ghi.println("TRALOI|" + tenKhach + "|" + noiDung);
        themDong("TOI|" + tenKhach + "|Bạn|" + LocalTime.now().format(GIO) + "|" + noiDung);
    }

    private synchronized void themDong(String dong) {
        lichSu.add(dong);
        if (lichSu.size() > SO_DONG_TOI_DA) {
            lichSu.remove(0);
            soDongDaBo++;
        }
    }

    public synchronized TinMoi layTinTu(int tu) {
        int batDau = Math.max(tu - soDongDaBo, 0);
        if (batDau > lichSu.size()) {
            batDau = lichSu.size();
        }
        List<String> dong = new ArrayList<>(lichSu.subList(batDau, lichSu.size()));
        return new TinMoi(soDongDaBo + lichSu.size(), dong);
    }

    public void dong() {
        if (!dangKetNoi) {
            return;
        }
        dangKetNoi = false;
        ghi.println("THOAT");
        try {
            socket.close();
        } catch (IOException e) {
            NHAT_KY.warn("Lỗi khi đóng cầu nối chat: {}", e.getMessage());
        }
    }

    @Override
    public void valueUnbound(HttpSessionBindingEvent event) {
        dong();
    }

    public boolean isDangKetNoi() {
        return dangKetNoi;
    }

    public boolean laNhanVien() {
        return nhanVien;
    }

    public String getTenDangNhap() {
        return tenDangNhap;
    }
}
