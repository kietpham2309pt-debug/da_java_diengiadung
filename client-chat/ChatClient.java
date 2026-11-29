import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.net.ConnectException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public class ChatClient {

    private static final PrintStream OUT = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);

    private static volatile boolean daThoat = false;
    private static volatile String khachGanNhat = null;

    public static void main(String[] args) {
        String may = args.length > 0 ? args[0] : "localhost";
        int cong = args.length > 1 ? Integer.parseInt(args[1]) : 9091;
        Scanner banPhim = new Scanner(System.in, StandardCharsets.UTF_8);
        OUT.println("=== CHAT HỖ TRỢ BEP NÈ - kết nối " + may + ":" + cong + " ===");
        try (Socket socket = new Socket(may, cong)) {
            BufferedReader doc = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter ghi = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            inDong(doc.readLine());

            String vaiTro = dangNhap(banPhim, doc, ghi);
            if (vaiTro == null) {
                ghi.println("THOAT");
                return;
            }
            boolean laNhanVien = vaiTro.equals("NHANVIEN");
            inHuongDan(laNhanVien);

            Thread luongNhan = new Thread(() -> nhanTin(doc), "nhan-tin");
            luongNhan.setDaemon(true);
            luongNhan.start();

            guiTin(banPhim, ghi, laNhanVien);
            luongNhan.join(2000);
        } catch (ConnectException e) {
            OUT.println("Chưa chạy server! Hãy chạy ứng dụng web trước rồi mở lại chat.");
        } catch (IOException e) {
            OUT.println("Mất kết nối: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String dangNhap(Scanner banPhim, BufferedReader doc, PrintWriter ghi) throws IOException {
        while (true) {
            String ten = hoi(banPhim, "Tên đăng nhập (bỏ trống để thoát)");
            if (ten == null || ten.isEmpty()) {
                return null;
            }
            String matKhau = hoi(banPhim, "Mật khẩu");
            if (matKhau == null) {
                return null;
            }
            ghi.println("DANGNHAP|" + ten + "|" + matKhau);
            String traLoi = doc.readLine();
            if (traLoi == null) {
                throw new IOException("Máy chủ đã đóng kết nối");
            }
            if (traLoi.startsWith("OK|")) {
                String[] phan = traLoi.split("\\|");
                OUT.println("Xin chào " + phan[1] + "!");
                return phan[2];
            }
            inDong(traLoi);
        }
    }

    private static void inHuongDan(boolean laNhanVien) {
        OUT.println("----------------------------------------------------------");
        if (laNhanVien) {
            OUT.println("Bạn đang trực chat với vai trò NHÂN VIÊN");
            OUT.println("  @tenKhach nội dung : trả lời một khách, ví dụ @khach1 Dạ em chào anh");
            OUT.println("  nội dung           : trả lời khách vừa nhắn gần nhất");
        } else {
            OUT.println("Bạn đang chat với cửa hàng Bep Nè");
            OUT.println("  nội dung           : gõ tin nhắn rồi bấm Enter để gửi");
        }
        OUT.println("  /online            : xem ai đang online");
        OUT.println("  /thoat             : thoát chat");
        OUT.println("----------------------------------------------------------");
    }

    private static void nhanTin(BufferedReader doc) {
        try {
            String dong;
            while ((dong = doc.readLine()) != null) {
                inDong(dong);
                if (dong.startsWith("TAMBIET")) {
                    break;
                }
            }
        } catch (IOException e) {
            if (!daThoat) {
                OUT.println("Mất kết nối với máy chủ");
            }
        }
        if (!daThoat) {
            daThoat = true;
            OUT.println("Máy chủ đã đóng kết nối, bấm Enter để thoát");
        }
    }

    private static void guiTin(Scanner banPhim, PrintWriter ghi, boolean laNhanVien) {
        while (!daThoat && banPhim.hasNextLine()) {
            String dong = banPhim.nextLine().trim();
            if (daThoat || dong.equalsIgnoreCase("/thoat")) {
                break;
            }
            if (dong.isEmpty()) {
                continue;
            }
            if (dong.equalsIgnoreCase("/online")) {
                ghi.println("ONLINE");
            } else if (laNhanVien) {
                traLoiKhach(dong, ghi);
            } else {
                ghi.println("GUI|" + dong);
            }
        }
        daThoat = true;
        ghi.println("THOAT");
    }

    private static void traLoiKhach(String dong, PrintWriter ghi) {
        String tenKhach = khachGanNhat;
        String noiDung = dong;
        if (dong.startsWith("@")) {
            int viTriCach = dong.indexOf(' ');
            if (viTriCach < 0) {
                OUT.println("Gõ theo dạng: @tenKhach nội dung");
                return;
            }
            tenKhach = dong.substring(1, viTriCach);
            noiDung = dong.substring(viTriCach + 1).trim();
        }
        if (tenKhach == null) {
            OUT.println("Chưa có khách nào nhắn, hãy gõ @tenKhach nội dung");
            return;
        }
        khachGanNhat = tenKhach;
        ghi.println("TRALOI|" + tenKhach + "|" + noiDung);
    }

    private static void inDong(String dong) {
        if (dong == null) {
            return;
        }
        String[] phan = dong.split("\\|", 5);
        switch (phan[0]) {
            case "TIN":
                khachGanNhat = phan[1];
                OUT.println("[" + phan[3] + "] " + phan[2] + " (" + phan[1] + "): " + phan[4]);
                break;
            case "THONGBAO":
            case "TAMBIET":
                OUT.println("** " + phan[1]);
                break;
            case "LOI":
                OUT.println("[LỖI] " + phan[1]);
                break;
            default:
                OUT.println(dong);
        }
    }

    private static String hoi(Scanner banPhim, String nhan) {
        OUT.print(nhan + ": ");
        if (!banPhim.hasNextLine()) {
            return null;
        }
        return banPhim.nextLine().trim();
    }
}
