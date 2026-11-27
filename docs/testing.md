# Hướng dẫn chạy test Backend trên DB cô lập (`lela_test`)

Các integration test BE sử dụng profile `test` (`LeLa_BE/src/test/resources/application-test.yaml`), tách biệt hoàn toàn khỏi CSDL dev `lela_db`. Cơ chế `TestDatasourceSafetyPostProcessor` sẽ dừng test ngay nếu `spring.datasource.url` không chứa `lela_test`.

## 1. Tạo hoặc làm sạch schema `lela_test`

`spring.flyway.clean-disabled` luôn giữ là `true`. Để tạo mới hoặc reset sạch DB test trước khi chạy Flyway `V1..V57`, chạy SQL:

```sql
DROP DATABASE IF EXISTS lela_test;
CREATE DATABASE lela_test CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

*(Với lần chạy đầu tiên không cần `DROP`, chỉ cần `CREATE DATABASE IF NOT EXISTS lela_test CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;`.)*

## 2. Biến môi trường

`application-test.yaml` không lưu giá trị mật khẩu mặc định. Trước khi chạy test, đặt biến môi trường `TEST_DB_PASSWORD` (và tùy chọn `TEST_DB_USERNAME`, mặc định `root`):

```powershell
$env:TEST_DB_PASSWORD = Read-Host -Prompt "TEST_DB_PASSWORD"
```

## 3. Chạy bộ test

```powershell
Set-Location LeLa_BE
.\mvnw.cmd test
```

Maven Surefire tự truyền `-DAPP_PROFILE=test` và `-Dspring.profiles.active=test`. Khi khởi động lần đầu trên schema trống, Flyway sẽ tự động chạy toàn bộ migration `V1..V57`.
