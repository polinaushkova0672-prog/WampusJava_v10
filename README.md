# Лабораторная работа № 3. Мир Вампуса

Логический агент исследует пещеру, сопоставляет показания датчиков и отмечает комнаты, безопасность которых доказана. Окно Swing показывает карту знаний, результаты логического вывода и журнал действий. Доступны ручное управление и автоматические шаги.

## Запуск

Требуется JDK 21. Откройте корень проекта в IntelliJ IDEA, выберите JDK 21 и запустите `Main` из `src/main/java`. Для проверки запустите `WampusTests` из `src/test/java`.

В PowerShell из корня проекта:

```powershell
javac -encoding UTF-8 -d out (Get-ChildItem src -Recurse -Filter *.java).FullName
java -cp out Main
java -cp out WampusTests
```
