# SuperBoost (Fabric, Minecraft 1.21.11)

Mod client tăng FPS, chạy được cả khi chơi server.

## Tính năng
- **Chất lượng thích ứng**: cứ vài giây đo FPS, thấp thì giảm render distance, đã chạm mức tối thiểu mà vẫn thấp thì giảm thêm entity distance, simulation distance, biome blend. FPS dư thì khôi phục dần. Thoát thế giới thì trả lại đúng cài đặt gốc.
- **Culling entity xa**: không vẽ entity xa hơn `entityCullDistance` block (trừ người chơi, entity to, entity phát sáng, entity đang chở người).
- **Giới hạn particle**: FPS thấp thì bỏ bớt particle mới sinh ra theo tỉ lệ.
- **Bảo vệ bộ nhớ**: heap vượt ngưỡng thì giảm chất lượng và ghi cảnh báo vào log.

## Lệnh trong game
- `/superboost status`  xem trạng thái hiện tại
- `/superboost toggle`  bật/tắt mod
- `/superboost reload`  nạp lại `config/superboost.json`

## Build
Cần JDK 21 và Gradle 9.x:

    gradle wrapper
    ./gradlew build

File mod nằm ở `build/libs/superboost-0.1.0.jar`.

## JVM flags giảm lag spike do GC (cho launcher)
Mod không đổi được cờ JVM, bạn dán vào ô JVM arguments của launcher:

    -Xms4G -Xmx4G -XX:+UseZGC -XX:+ZGenerational -XX:+AlwaysPreTouch

Máy ít RAM thì giảm `4G` xuống `3G` hoặc `2G`. Nếu có sẵn Java 25 thì bỏ `-XX:+ZGenerational` vì đã là mặc định.

## Chưa làm
- Tối ưu chunk loading/meshing và logic tick server: cần can thiệp sâu vào engine render, nên dùng kèm Sodium (chunk render) và Lithium (tick logic) thì hiệu quả hơn.
- Code chưa được biên dịch thử. Mixin đặt `require = 0` nên nếu sai tên method thì chỉ mất tính năng đó và có cảnh báo trong log, game không crash. Lỗi biên dịch về tên class/method thì gửi log để sửa.
