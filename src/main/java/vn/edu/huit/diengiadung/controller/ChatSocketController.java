package vn.edu.huit.diengiadung.controller;

import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import vn.edu.huit.diengiadung.entity.TaiKhoan;
import vn.edu.huit.diengiadung.mang.KetNoiChatWeb;
import vn.edu.huit.diengiadung.mang.MayChuChat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
public class ChatSocketController {

    private static final String KHOA_KET_NOI = "ketNoiChat";
    private static final int DO_DAI_TOI_DA = 500;

    private final ObjectProvider<MayChuChat> mayChuChat;

    public ChatSocketController(ObjectProvider<MayChuChat> mayChuChat) {
        this.mayChuChat = mayChuChat;
    }

    @GetMapping("/admin/chat-socket")
    public String trangChatQuanTri() {
        return "admin/chat-socket";
    }

    @PostMapping("/chat-socket/mo")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> moChat(HttpSession phien) {
        TaiKhoan taiKhoan = layTaiKhoan(phien);
        if (taiKhoan == null) {
            return baoLoi(HttpStatus.UNAUTHORIZED, "Bạn cần đăng nhập để chat với cửa hàng");
        }
        KetNoiChatWeb ketNoi = layKetNoi(phien, taiKhoan);
        if (ketNoi == null || !ketNoi.isDangKetNoi()) {
            MayChuChat mayChu = mayChuChat.getIfAvailable();
            if (mayChu == null || !mayChu.isRunning()) {
                return baoLoi(HttpStatus.SERVICE_UNAVAILABLE, "Máy chủ chat đang tắt, bạn vui lòng thử lại sau");
            }
            try {
                ketNoi = new KetNoiChatWeb(mayChu.getCong(), mayChu.taoMaDangNhap(taiKhoan),
                        taiKhoan.getTenDangNhap(), taiKhoan.laQuanTri());
            } catch (IOException e) {
                return baoLoi(HttpStatus.SERVICE_UNAVAILABLE, "Không kết nối được máy chủ chat: " + e.getMessage());
            }
            phien.setAttribute(KHOA_KET_NOI, ketNoi);
        }
        Map<String, Object> ketQua = new HashMap<>();
        ketQua.put("hoTen", taiKhoan.getHoTen());
        ketQua.put("nhanVien", taiKhoan.laQuanTri());
        return ResponseEntity.ok(ketQua);
    }

    @GetMapping("/chat-socket/tin-moi")
    @ResponseBody
    public Map<String, Object> layTinMoi(@RequestParam(defaultValue = "0") int tu, HttpSession phien) {
        Map<String, Object> ketQua = new HashMap<>();
        KetNoiChatWeb ketNoi = layKetNoi(phien, layTaiKhoan(phien));
        if (ketNoi == null) {
            ketQua.put("daMo", false);
            return ketQua;
        }
        KetNoiChatWeb.TinMoi tinMoi = ketNoi.layTinTu(tu);
        List<Map<String, String>> danhSach = new ArrayList<>();
        for (String dong : tinMoi.dong()) {
            danhSach.add(chuyenDong(dong));
        }
        ketQua.put("daMo", true);
        ketQua.put("dangKetNoi", ketNoi.isDangKetNoi());
        ketQua.put("tiepTheo", tinMoi.tiepTheo());
        ketQua.put("tin", danhSach);
        return ketQua;
    }

    @PostMapping("/chat-socket/gui")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> guiTin(@RequestParam(defaultValue = "") String noiDung,
                                                      @RequestParam(required = false) String tenKhach,
                                                      HttpSession phien) {
        KetNoiChatWeb ketNoi = layKetNoi(phien, layTaiKhoan(phien));
        if (ketNoi == null || !ketNoi.isDangKetNoi()) {
            return baoLoi(HttpStatus.CONFLICT, "Khung chat chưa mở hoặc đã mất kết nối, bạn hãy mở lại khung chat");
        }
        String tin = lamSach(noiDung);
        if (tin.isEmpty()) {
            return baoLoi(HttpStatus.BAD_REQUEST, "Bạn chưa nhập nội dung tin nhắn");
        }
        if (tin.length() > DO_DAI_TOI_DA) {
            return baoLoi(HttpStatus.BAD_REQUEST, "Tin nhắn tối đa " + DO_DAI_TOI_DA + " ký tự");
        }
        if (ketNoi.laNhanVien()) {
            String khach = lamSach(tenKhach == null ? "" : tenKhach).replace("|", "");
            if (khach.isEmpty()) {
                return baoLoi(HttpStatus.BAD_REQUEST, "Bạn hãy chọn khách cần trả lời ở danh sách bên trái");
            }
            ketNoi.traLoi(khach, tin);
        } else {
            ketNoi.guiTin(tin);
        }
        Map<String, Object> ketQua = new HashMap<>();
        ketQua.put("daGui", true);
        return ResponseEntity.ok(ketQua);
    }

    private Map<String, String> chuyenDong(String dong) {
        String[] phan = dong.split("\\|", 5);
        Map<String, String> tin = new HashMap<>();
        tin.put("loai", phan[0]);
        if ((phan[0].equals("TIN") || phan[0].equals("TOI")) && phan.length == 5) {
            tin.put("ten", phan[1]);
            tin.put("hoTen", phan[2]);
            tin.put("gio", phan[3]);
            tin.put("noiDung", phan[4]);
        } else {
            tin.put("noiDung", phan.length > 1 ? dong.substring(dong.indexOf('|') + 1) : dong);
        }
        return tin;
    }

    private static String lamSach(String chuoi) {
        return chuoi.replace('\r', ' ').replace('\n', ' ').trim();
    }

    private static TaiKhoan layTaiKhoan(HttpSession phien) {
        Object nguoiDung = phien.getAttribute("taiKhoan");
        return nguoiDung instanceof TaiKhoan taiKhoan ? taiKhoan : null;
    }

    private static KetNoiChatWeb layKetNoi(HttpSession phien, TaiKhoan taiKhoan) {
        if (taiKhoan == null || !(phien.getAttribute(KHOA_KET_NOI) instanceof KetNoiChatWeb ketNoi)) {
            return null;
        }
        if (!ketNoi.getTenDangNhap().equals(taiKhoan.getTenDangNhap())) {
            phien.removeAttribute(KHOA_KET_NOI);
            return null;
        }
        return ketNoi;
    }

    private static ResponseEntity<Map<String, Object>> baoLoi(HttpStatus maLoi, String thongBao) {
        Map<String, Object> ketQua = new HashMap<>();
        ketQua.put("loi", thongBao);
        return ResponseEntity.status(maLoi).body(ketQua);
    }
}
