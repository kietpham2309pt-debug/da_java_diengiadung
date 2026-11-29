(function () {
  'use strict';

  if (!window.fetch || !window.FormData || !window.URLSearchParams) return;

  var CHU_KY = 2000;

  function layTinMoi(diaChi, tu) {
    return fetch(diaChi + '?tu=' + tu, { headers: { 'X-Requested-With': 'XMLHttpRequest' } })
      .then(function (r) { return r.json(); });
  }

  function guiForm(diaChi, form) {
    return fetch(diaChi, {
      method: 'POST',
      body: new URLSearchParams(new FormData(form)),
      headers: { 'X-Requested-With': 'XMLHttpRequest' }
    }).then(function (r) {
      return r.json().catch(function () { return {}; }).then(function (ketQua) {
        if (!r.ok) throw new Error(ketQua.loi || 'Không gửi được, bạn hãy tải lại trang rồi thử lại');
        return ketQua;
      });
    });
  }

  function taoDongTin(tin) {
    var dong = document.createElement('div');
    if (tin.loai === 'TIN' || tin.loai === 'TOI') {
      dong.className = 'chat__dong' + (tin.loai === 'TOI' ? ' chat__dong--toi' : '');
      var bong = document.createElement('div');
      bong.className = 'chat__bong';
      bong.textContent = tin.noiDung;
      var phu = document.createElement('span');
      phu.className = 'chat__phu';
      phu.textContent = (tin.loai === 'TOI' ? 'Bạn' : tin.hoTen) + ' · ' + tin.gio;
      dong.appendChild(bong);
      dong.appendChild(phu);
    } else {
      dong.className = 'chat__dong chat__dong--he-thong' + (tin.loai === 'LOI' ? ' chat__dong--loi' : '');
      dong.textContent = tin.noiDung;
    }
    return dong;
  }

  function cuonXuongCuoi(vung) {
    vung.scrollTop = vung.scrollHeight;
  }

  function nhoTrangThai(khoa, giaTri) {
    try {
      if (giaTri === undefined) return window.sessionStorage.getItem(khoa);
      window.sessionStorage.setItem(khoa, giaTri);
    } catch (e) {
      return null;
    }
  }

  var hopChat = document.getElementById('chat');
  if (hopChat) khungChatKhach(hopChat);

  var trangQt = document.getElementById('chat-qt');
  if (trangQt) trangChatQuanTri(trangQt);

  function khungChatKhach(hop) {
    var nut = document.getElementById('chat-nut');
    var khung = document.getElementById('chat-khung');
    var nutDong = document.getElementById('chat-dong');
    var dem = document.getElementById('chat-dem');
    var trangThai = document.getElementById('chat-trang-thai');
    var vung = document.getElementById('chat-tin');
    var loiMoi = document.getElementById('chat-trong');
    var form = document.getElementById('chat-form');
    var daDangNhap = hop.getAttribute('data-dang-nhap') === 'true';
    var tiepTheo = 0;
    var chuaDoc = 0;
    var daMo = false;
    var lanDau = true;
    var hen = null;

    function capNhatDem() {
      dem.hidden = chuaDoc === 0;
      dem.textContent = chuaDoc > 9 ? '9+' : String(chuaDoc);
    }

    function themDong(tin) {
      if (!vung) return;
      if (loiMoi) loiMoi.hidden = true;
      vung.appendChild(taoDongTin(tin));
      cuonXuongCuoi(vung);
    }

    function moKhung() {
      khung.hidden = false;
      nut.setAttribute('aria-expanded', 'true');
      chuaDoc = 0;
      capNhatDem();
      nhoTrangThai('chatDangMo', '1');
      if (daDangNhap && !daMo) ketNoi();
      if (vung) cuonXuongCuoi(vung);
      if (form) form.noiDung.focus();
    }

    function dongKhung() {
      khung.hidden = true;
      nut.setAttribute('aria-expanded', 'false');
      nhoTrangThai('chatDangMo', '0');
    }

    function ketNoi() {
      trangThai.textContent = 'Đang kết nối với cửa hàng...';
      return guiForm(hop.getAttribute('data-mo'), form).then(function () {
        daMo = true;
        trangThai.textContent = 'Đã kết nối, nhân viên sẽ trả lời bạn tại đây';
        layTin();
        return true;
      }).catch(function (loi) {
        trangThai.textContent = 'Chưa kết nối được với cửa hàng';
        themDong({ loai: 'LOI', noiDung: loi.message });
        return false;
      });
    }

    function layTin() {
      clearTimeout(hen);
      layTinMoi(hop.getAttribute('data-tin'), tiepTheo).then(function (ketQua) {
        if (!ketQua.daMo) {
          daMo = false;
          return;
        }
        daMo = true;
        tiepTheo = ketQua.tiepTheo;
        ketQua.tin.forEach(function (tin) {
          themDong(tin);
          if (tin.loai === 'TIN' && khung.hidden && !lanDau) chuaDoc++;
          if (tin.loai === 'THONGBAO') trangThai.textContent = tin.noiDung;
        });
        lanDau = false;
        capNhatDem();
        if (ketQua.dangKetNoi) {
          hen = setTimeout(layTin, CHU_KY);
        } else {
          daMo = false;
          trangThai.textContent = 'Mất kết nối, bạn hãy đóng rồi mở lại khung chat';
        }
      }).catch(function () {
        hen = setTimeout(layTin, CHU_KY * 3);
      });
    }

    nut.addEventListener('click', function () {
      if (khung.hidden) moKhung(); else dongKhung();
    });
    nutDong.addEventListener('click', dongKhung);

    if (form) {
      form.addEventListener('submit', function (e) {
        e.preventDefault();
        var o = form.noiDung;
        if (!o.value.trim()) return;
        var gui = function () {
          return guiForm(form.action, form).then(function () {
            o.value = '';
            layTin();
          });
        };
        var viec = daMo ? gui() : ketNoi().then(function (thanhCong) {
          if (thanhCong) return gui();
        });
        viec.catch(function (loi) {
          themDong({ loai: 'LOI', noiDung: loi.message });
        });
      });
    }

    if (daDangNhap) layTin();
    if (nhoTrangThai('chatDangMo') === '1') moKhung();
  }

  function trangChatQuanTri(qt) {
    var ds = document.getElementById('chat-qt-ds');
    var trong = document.getElementById('chat-qt-trong');
    var trangThai = document.getElementById('chat-qt-trang-thai');
    var vung = document.getElementById('chat-qt-tin');
    var tenDangChon = document.getElementById('chat-qt-ten');
    var phuDangChon = document.getElementById('chat-qt-phu');
    var form = document.getElementById('chat-qt-form');
    var oKhach = document.getElementById('chat-qt-khach');
    var hoiThoai = {};
    var thuTu = [];
    var dangChon = null;
    var tiepTheo = 0;
    var lanDau = true;
    var hen = null;

    function layKhach(ten, hoTen) {
      if (!hoiThoai[ten]) {
        hoiThoai[ten] = { hoTen: hoTen || ten, tin: [], chuaDoc: 0, online: false };
        thuTu.push(ten);
      }
      if (hoTen) hoiThoai[ten].hoTen = hoTen;
      return hoiThoai[ten];
    }

    function duaLenDau(ten) {
      thuTu.splice(thuTu.indexOf(ten), 1);
      thuTu.unshift(ten);
    }

    function docThongBao(noiDung) {
      var m = noiDung.match(/^Khách (.+) \(([^)]+)\) vừa vào phòng chat$/);
      if (m) {
        layKhach(m[2], m[1]).online = true;
        return;
      }
      m = noiDung.match(/^Khách (.+) \(([^)]+)\) đã rời phòng chat$/);
      if (m) {
        layKhach(m[2], m[1]).online = false;
        return;
      }
      m = noiDung.match(/^Khách đang online: (.+)$/);
      if (m) {
        m[1].split(', ').forEach(function (muc) {
          var k = muc.match(/^(\S+) \((.+)\)$/);
          if (k) layKhach(k[1], k[2]).online = true;
        });
      }
    }

    function veDanhSach() {
      ds.innerHTML = '';
      trong.hidden = thuTu.length > 0;
      thuTu.forEach(function (ten) {
        var k = hoiThoai[ten];
        var cuoi = k.tin.length ? k.tin[k.tin.length - 1] : null;
        var li = document.createElement('li');
        var nutKhach = document.createElement('button');
        nutKhach.type = 'button';
        nutKhach.className = 'chat-qt__khach' + (ten === dangChon ? ' dang-chon' : '');
        var cham = document.createElement('span');
        cham.className = 'chat-qt__cham' + (k.online ? ' dang-online' : '');
        var b = document.createElement('b');
        b.textContent = k.hoTen;
        var nho = document.createElement('small');
        nho.textContent = ten + (cuoi ? ' · ' + (cuoi.loai === 'TOI' ? 'Bạn: ' : '') + cuoi.noiDung : ' · chưa nhắn tin');
        nutKhach.appendChild(cham);
        nutKhach.appendChild(b);
        nutKhach.appendChild(nho);
        if (k.chuaDoc > 0) {
          var so = document.createElement('span');
          so.className = 'chat__dem';
          so.textContent = k.chuaDoc > 9 ? '9+' : String(k.chuaDoc);
          nutKhach.appendChild(so);
        }
        nutKhach.addEventListener('click', function () { chonKhach(ten); });
        li.appendChild(nutKhach);
        ds.appendChild(li);
      });
    }

    function veHoiThoai() {
      vung.innerHTML = '';
      if (!dangChon) return;
      var k = hoiThoai[dangChon];
      tenDangChon.textContent = k.hoTen;
      phuDangChon.textContent = dangChon + (k.online ? ' · đang online' : ' · không online');
      k.tin.forEach(function (tin) { vung.appendChild(taoDongTin(tin)); });
      cuonXuongCuoi(vung);
    }

    function chonKhach(ten) {
      dangChon = ten;
      hoiThoai[ten].chuaDoc = 0;
      oKhach.value = ten;
      form.noiDung.disabled = false;
      form.querySelector('button').disabled = false;
      veDanhSach();
      veHoiThoai();
      form.noiDung.focus();
    }

    function xuLyTin(tin) {
      if (tin.loai === 'TIN') {
        var k = layKhach(tin.ten, tin.hoTen);
        k.tin.push(tin);
        if (tin.ten !== dangChon && !lanDau) k.chuaDoc++;
        duaLenDau(tin.ten);
        if (!dangChon) chonKhach(tin.ten);
      } else if (tin.loai === 'TOI') {
        layKhach(tin.ten).tin.push(tin);
        duaLenDau(tin.ten);
      } else {
        trangThai.textContent = tin.noiDung;
        if (tin.loai === 'THONGBAO') docThongBao(tin.noiDung);
        if (tin.loai === 'LOI' && dangChon) hoiThoai[dangChon].tin.push(tin);
      }
    }

    function layTin() {
      clearTimeout(hen);
      layTinMoi(qt.getAttribute('data-tin'), tiepTheo).then(function (ketQua) {
        if (!ketQua.daMo) {
          trangThai.textContent = 'Chưa kết nối máy chủ chat, hãy tải lại trang';
          return;
        }
        tiepTheo = ketQua.tiepTheo;
        if (ketQua.tin.length) {
          ketQua.tin.forEach(xuLyTin);
          veDanhSach();
          veHoiThoai();
        }
        lanDau = false;
        if (ketQua.dangKetNoi) {
          hen = setTimeout(layTin, CHU_KY);
        } else {
          trangThai.textContent = 'Mất kết nối máy chủ chat, hãy tải lại trang';
        }
      }).catch(function () {
        hen = setTimeout(layTin, CHU_KY * 3);
      });
    }

    form.addEventListener('submit', function (e) {
      e.preventDefault();
      if (!dangChon || !form.noiDung.value.trim()) return;
      guiForm(form.action, form).then(function () {
        form.noiDung.value = '';
        layTin();
      }).catch(function (loi) {
        hoiThoai[dangChon].tin.push({ loai: 'LOI', noiDung: loi.message });
        veHoiThoai();
      });
    });

    veDanhSach();
    guiForm(qt.getAttribute('data-mo'), form).then(function () {
      trangThai.textContent = 'Đã kết nối máy chủ chat, đang chờ khách nhắn tin';
      layTin();
    }).catch(function (loi) {
      trangThai.textContent = loi.message;
    });
  }
})();
