package vn.edu.huit.diengiadung.mang;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import vn.edu.huit.diengiadung.entity.TaiKhoan;
import vn.edu.huit.diengiadung.service.TaiKhoanService;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
@ConditionalOnProperty(name = "chat.socket.bat", havingValue = "true", matchIfMissing = true)
public class MayChuChat implements SmartLifecycle {

    private static final Logger NHAT_KY = LoggerFactory.getLogger(MayChuChat.class);
    private static final DateTimeFormatter GIO = DateTimeFormatter.ofPattern("HH:mm");
    private static final int SO_TIN_CHO_TOI_DA = 100;

    private final TaiKhoanService taiKhoanService;
    private final int cong;
    private final List<PhienChatSocket> dangOnline = new CopyOnWriteArrayList<>();
    private final List<String> tinChoNhanVien = new ArrayList<>();
    private final Map<String, TaiKhoan> maDangNhapWeb = new ConcurrentHashMap<>();

    private ServerSocket mayChu;
    private volatile boolean dangChay;
    private int soThuTu;

    public MayChuChat(TaiKhoanService taiKhoanService,
                      @Value("${chat.socket.cong:9091}") int cong) {
        this.taiKhoanService = taiKhoanService;
        this.cong = cong;
    }

    @Override
    public void start() {
        try {
            mayChu = new ServerSocket(cong);
        } catch (IOException e) {
            NHAT_KY.error("Không mở được cổng {} cho máy chủ chat: {}", cong, e.getMessage());
            return;
        }
        dangChay = true;
        Thread luongCho = new Thread(this::choKetNoi, "chat-lang-nghe");
        luongCho.setDaemon(true);
        luongCho.start();
        NHAT_KY.info("Máy chủ chat đang lắng nghe cổng {}", getCong());
    }

    private void choKetNoi() {
        while (dangChay) {
            try {
                Socket ketNoi = mayChu.accept();
                soThuTu++;
                Thread luong = new Thread(new PhienChatSocket(ketNoi, this), "chat-client-" + soThuTu);
                luong.setDaemon(true);
                luong.start();
            } catch (IOException e) {
                if (dangChay) {
                    NHAT_KY.warn("Không nhận được kết nối chat: {}", e.getMessage());
                }
            }
        }
    }

    public TaiKhoan kiemTraDangNhap(String tenDangNhap, String matKhau) {
        return taiKhoanService.dangNhap(tenDangNhap, matKhau);
    }

    public String taoMaDangNhap(TaiKhoan taiKhoan) {
        String ma = UUID.randomUUID().toString();
        maDangNhapWeb.put(ma, taiKhoan);
        return ma;
    }

    public TaiKhoan layTaiKhoanTheoMa(String ma) {
        if (ma == null || ma.isBlank()) {
            return null;
        }
        return maDangNhapWeb.remove(ma.trim());
    }

    public synchronized void vaoPhong(PhienChatSocket phien) {
        phien.gui("OK|" + phien.getHoTen() + "|" + (phien.laNhanVien() ? "NHANVIEN" : "KHACH"));
        dangOnline.add(phien);
        if (phien.laNhanVien()) {
            for (PhienChatSocket p : layKhachOnline()) {
                p.gui("THONGBAO|Nhân viên " + phien.getHoTen() + " đang trực tuyến");
            }
            phien.gui("THONGBAO|" + moTaKhachOnline());
            if (!tinChoNhanVien.isEmpty()) {
                phien.gui("THONGBAO|Có " + tinChoNhanVien.size() + " tin nhắn của khách gửi lúc chưa có nhân viên trực:");
                for (String tin : tinChoNhanVien) {
                    phien.gui(tin);
                }
                tinChoNhanVien.clear();
            }
        } else {
            for (PhienChatSocket nv : layNhanVienOnline()) {
                nv.gui("THONGBAO|Khách " + phien.getHoTen() + " (" + phien.getTenDangNhap() + ") vừa vào phòng chat");
            }
            phien.gui("THONGBAO|" + moTaNhanVienOnline());
        }
    }

    public synchronized void roiPhong(PhienChatSocket phien) {
        dangOnline.remove(phien);
        if (!phien.laNhanVien()) {
            for (PhienChatSocket nv : layNhanVienOnline()) {
                nv.gui("THONGBAO|Khách " + phien.getHoTen() + " (" + phien.getTenDangNhap() + ") đã rời phòng chat");
            }
        }
    }

    public synchronized void khachGuiTin(PhienChatSocket khach, String noiDung) {
        String tin = taoTin(khach, noiDung);
        List<PhienChatSocket> nhanVien = layNhanVienOnline();
        if (nhanVien.isEmpty()) {
            if (tinChoNhanVien.size() < SO_TIN_CHO_TOI_DA) {
                tinChoNhanVien.add(tin);
            }
            khach.gui("THONGBAO|Chưa có nhân viên trực tuyến, tin nhắn đã được lưu lại và sẽ chuyển khi có người trực");
            return;
        }
        for (PhienChatSocket nv : nhanVien) {
            nv.gui(tin);
        }
    }

    public synchronized boolean nhanVienTraLoi(PhienChatSocket nhanVien, String tenKhach, String noiDung) {
        boolean daGui = false;
        String tin = taoTin(nhanVien, noiDung);
        for (PhienChatSocket p : layKhachOnline()) {
            if (p.getTenDangNhap().equalsIgnoreCase(tenKhach)) {
                p.gui(tin);
                daGui = true;
            }
        }
        return daGui;
    }

    public String moTaKhachOnline() {
        List<PhienChatSocket> khach = layKhachOnline();
        if (khach.isEmpty()) {
            return "Chưa có khách nào online";
        }
        List<String> ten = new ArrayList<>();
        for (PhienChatSocket p : khach) {
            String moTa = p.getTenDangNhap() + " (" + p.getHoTen() + ")";
            if (!ten.contains(moTa)) {
                ten.add(moTa);
            }
        }
        return "Khách đang online: " + String.join(", ", ten);
    }

    public String moTaNhanVienOnline() {
        int soNhanVien = layNhanVienOnline().size();
        if (soNhanVien == 0) {
            return "Hiện chưa có nhân viên trực, bạn cứ nhắn, cửa hàng sẽ trả lời sau";
        }
        return "Có " + soNhanVien + " nhân viên đang trực, bạn hãy nhắn tin cho cửa hàng";
    }

    private String taoTin(PhienChatSocket nguoiGui, String noiDung) {
        return "TIN|" + nguoiGui.getTenDangNhap() + "|" + nguoiGui.getHoTen() + "|"
                + LocalTime.now().format(GIO) + "|" + noiDung;
    }

    private List<PhienChatSocket> layNhanVienOnline() {
        List<PhienChatSocket> ketQua = new ArrayList<>();
        for (PhienChatSocket p : dangOnline) {
            if (p.laNhanVien()) {
                ketQua.add(p);
            }
        }
        return ketQua;
    }

    private List<PhienChatSocket> layKhachOnline() {
        List<PhienChatSocket> ketQua = new ArrayList<>();
        for (PhienChatSocket p : dangOnline) {
            if (!p.laNhanVien()) {
                ketQua.add(p);
            }
        }
        return ketQua;
    }

    @Override
    public void stop() {
        dangChay = false;
        try {
            if (mayChu != null) {
                mayChu.close();
            }
        } catch (IOException e) {
            NHAT_KY.warn("Lỗi khi đóng cổng máy chủ chat: {}", e.getMessage());
        }
        for (PhienChatSocket p : dangOnline) {
            p.dongKetNoi();
        }
        NHAT_KY.info("Máy chủ chat đã dừng");
    }

    @Override
    public boolean isRunning() {
        return dangChay;
    }

    public int getCong() {
        return mayChu == null ? cong : mayChu.getLocalPort();
    }

    public int getSoNguoiOnline() {
        return dangOnline.size();
    }
}
