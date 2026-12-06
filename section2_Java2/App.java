package section2_Java2; // このクラスがsection2_Java2パッケージに属することを示します。

import com.sun.net.httpserver.HttpServer; // Java標準のWebサーバーを使います。
import java.io.IOException; // 通信で起きるエラーを扱います。
import java.io.OutputStream; // ブラウザへ返すデータを書き込みます。
import java.net.InetSocketAddress; // サーバーのポート番号を指定します。
import java.net.URLDecoder; // フォームから届いたURL形式の文字を元に戻します。
import java.nio.charset.StandardCharsets; // 日本語を扱えるUTF-8形式を使います。
import java.nio.file.Path; // データベースファイルの場所を表します。
import java.sql.Connection; // SQLiteデータベースへの接続を扱います。
import java.sql.DriverManager; // SQLiteへの接続を作ります。
import java.sql.PreparedStatement; // SQLに値を安全に渡して実行します。
import java.sql.ResultSet; // SELECTの結果を読み取ります。
import java.sql.SQLException; // データベースのエラーを扱います。
import java.time.LocalDate; // 時刻を含まない期限の日付を扱います。
import java.time.ZoneId; // 今日の日付を判定するタイムゾーンを指定します。
import java.time.format.DateTimeParseException; // 不正な日付の入力を扱います。
import java.time.temporal.ChronoUnit; // 今日から期限までの日数を計算します。
import java.util.ArrayList; // SELECTの結果をTodoリストにまとめます。
import java.util.List; // Todoを順番に管理するリストを使います。

public class App { // Webサーバーを起動するクラスです。
    public static void main(String[] args) throws IOException { // プログラムの開始地点です。
        List<Todo> todos = new ArrayList<>(); // サーバー起動時に一度だけ空のTodoリストを作ります。
        Path databasePath = Path.of("todos2.db"); // Javapg2フォルダ内のSQLiteデータベースを指定します。
        try { // SQLiteドライバーを読み込み、テーブルと保存済みTodoを準備します。
            Class.forName("org.sqlite.JDBC"); // SQLite JDBCライブラリのドライバーを読み込みます。
            initializeDatabase(databasePath); // todosテーブルがなければ作成します。
            todos.addAll(selectTodos(databasePath)); // データベースのTodoを起動時のリストに復元します。
        } catch (ClassNotFoundException | SQLException exception) { // ドライバーやデータベースの準備に失敗した場合です。
            System.err.println("SQLiteの準備に失敗しました: " + exception.getMessage()); // 原因をターミナルに表示します。
            return; // データベースを使えないためサーバーを起動せず終了します。
        } // 起動時のデータベース準備はここまでです。
        HttpServer server = HttpServer.create(new InetSocketAddress(8081), 0); // 8081番ポートでサーバーを作ります。
        server.createContext("/", exchange -> { // すべてのURLへのリクエストを受け取ります。
            String path = exchange.getRequestURI().getPath(); // URLのパスを取得します。
            String method = exchange.getRequestMethod(); // GETやPOSTなどの通信方法を取得します。
            String message; // ブラウザへ返す文章またはHTMLを入れます。
            String contentType = "text/plain; charset=UTF-8"; // 通常の返事はUTF-8のテキストとして返します。
            int status = 200; // 返事の状態を表す番号を成功に設定します。

            if (path.equals("/api/todos") && method.equals("GET")) { // JSON形式のTodo一覧APIへアクセスした場合です。
                contentType = "application/json; charset=UTF-8"; // UTF-8のJSONとして返すことをブラウザに伝えます。
                try { // SQLiteからTodo一覧を読み取ります。
                    message = toJson(selectTodos(databasePath)); // SELECT結果をJSON文字列に変換します。
                } catch (SQLException exception) { // データベースから一覧を取得できない場合です。
                    status = 500; // サーバー内部でエラーが起きたことを示します。
                    message = "{\"error\":\"Todo一覧を取得できませんでした\"}"; // API利用側へJSON形式でエラーを返します。
                    System.err.println("APIのTodo一覧取得に失敗しました: " + exception.getMessage()); // 原因をターミナルに表示します。
                } // APIの取得処理はここまでです。
            } else if (path.equals("/") && method.equals("GET")) { // トップページを開いた場合です。
                try { // 最新のTodoをデータベースから読み直します。
                    refreshTodos(todos, databasePath); // 既存リストをSELECT結果に更新します。
                } catch (SQLException exception) { // 一覧取得に失敗した場合です。
                    System.err.println("Todo一覧の取得に失敗しました: " + exception.getMessage()); // 原因をターミナルに表示します。
                } // 一覧取得時のエラー処理はここまでです。
                message = createTodoPage(todos); // 保存中のTodoを一覧にしたページを作ります。
                contentType = "text/html; charset=UTF-8"; // ブラウザにUTF-8のHTMLだと伝えます。
            } else if (path.equals("/add") && method.equals("POST")) { // フォームからTodoが送信された場合です。
                String form = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8); // POST本文をUTF-8で読み込みます。
                String todo = ""; // 入力欄が空の場合に備えて空文字を初期値にします。
                String dueDateText = ""; // 期限が送られない従来のフォームにも対応します。
                for (String parameter : form.split("&")) { // フォームの項目を一つずつ確認します。
                    String[] pair = parameter.split("=", 2); // 項目を名前と値に分けます。
                    if (pair.length == 2 && pair[0].equals("todo")) { // todoという名前の項目を探します。
                        todo = URLDecoder.decode(pair[1], StandardCharsets.UTF_8).strip(); // 日本語を復元し、半角・全角を含む前後の空白を取り除きます。
                    } else if (pair.length == 2 && pair[0].equals("dueDate")) { // 期限欄を読み取ります。
                        dueDateText = URLDecoder.decode(pair[1], StandardCharsets.UTF_8).strip(); // 空欄は期限なしとして扱います。
                    } // todo項目かどうかの確認はここまでです。
                } // フォーム項目の確認はここまでです。
                LocalDate dueDate = null; // 未指定の期限はnullにします。
                try { // 実在する日付だけを保存します。
                    if (!dueDateText.isEmpty()) {
                        if (!dueDateText.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") || dueDateText.startsWith("0000")) {
                            throw new DateTimeParseException("期限の形式が不正です", dueDateText, 0);
                        }
                        dueDate = LocalDate.parse(dueDateText); // うるう年を含め、年月日を検証します。
                    }
                } catch (DateTimeParseException exception) {
                    byte[] error = "期限は有効な日付（YYYY-MM-DD）で入力してください。".getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
                    exchange.sendResponseHeaders(400, error.length); // 不正な期限では登録しません。
                    try (OutputStream output = exchange.getResponseBody()) {
                        output.write(error);
                    }
                    return;
                }
                if (!todo.isBlank()) { // 半角や全角などの空白だけではない場合に登録します。
                    synchronized (todos) { // 同時に届いたリクエストがリストを壊さないようにします。
                        try { // Todoをデータベースに追加します。
                            insertTodo(databasePath, todo, dueDate); // 内容と期限を一緒に登録します。
                            refreshTodos(todos, databasePath); // SELECT結果で画面用リストも更新します。
                        } catch (SQLException exception) { // 追加または再読み込みに失敗した場合です。
                            System.err.println("Todoの追加に失敗しました: " + exception.getMessage()); // 原因をターミナルに表示します。
                        } // 追加処理のエラー対応はここまでです。
                    } // リストへの追加処理はここまでです。
                } // 入力が空でない場合の処理はここまでです。
                exchange.getResponseHeaders().set("Location", "/"); // 登録後に戻るトップページを指定します。
                exchange.sendResponseHeaders(303, -1); // ブラウザにトップページへ移動するよう伝えます。
                exchange.close(); // このリクエストへの応答を閉じます。
                return; // 残りの応答処理を行わずに終了します。
            } else if (path.equals("/done") && method.equals("GET")) { // /done?id=2のように完了するTodoを指定した場合です。
                String query = exchange.getRequestURI().getRawQuery(); // URLに付いたidなどの追加情報を取得します。
                String idText = ""; // idがない場合に備えて空文字にします。
                if (query != null) { // 追加情報がある場合だけidを探します。
                    for (String parameter : query.split("&")) { // 追加情報を項目ごとに分けます。
                        String[] pair = parameter.split("=", 2); // 項目を名前と値に分けます。
                        if (pair.length == 2 && pair[0].equals("id")) { // idという項目を見つけた場合です。
                            idText = URLDecoder.decode(pair[1], StandardCharsets.UTF_8); // idの値を読み取ります。
                        } // id項目の確認はここまでです。
                    } // 追加情報の確認はここまでです。
                } // 追加情報がある場合の処理はここまでです。
                try { // idが数字でない場合にもサーバーが止まらないようにします。
                    int id = Integer.parseInt(idText); // 文字列のidを整数に変換します。
                    synchronized (todos) { // Todoを更新してから一覧用リストも更新します。
                        try { // データベースの完了状態を更新します。
                            updateTodo(databasePath, id); // UPDATE文で指定IDだけを完了にします。
                            refreshTodos(todos, databasePath); // SELECT結果で画面用リストも更新します。
                        } catch (SQLException exception) { // 更新または再読み込みに失敗した場合です。
                            System.err.println("Todoの完了処理に失敗しました: " + exception.getMessage()); // 原因をターミナルに表示します。
                        } // 完了処理のエラー対応はここまでです。
                    } // データベースの更新処理はここまでです。
                } catch (IllegalArgumentException exception) { // idが空や数字以外など不正な場合です。
                    // 不正なidは無視し、一覧画面へ戻します。
                } // idの変換と更新はここまでです。
                exchange.getResponseHeaders().set("Location", "/"); // 処理後に戻る一覧画面を指定します。
                exchange.sendResponseHeaders(303, -1); // ブラウザに一覧画面へ移動するよう伝えます。
                exchange.close(); // このリクエストへの応答を閉じます。
                return; // 残りの応答処理を行わずに終了します。
            } else if (path.equals("/delete") && method.equals("GET")) { // /delete?id=2のように削除するTodoを指定した場合です。
                String query = exchange.getRequestURI().getRawQuery(); // URLに付いたidなどの追加情報を取得します。
                String idText = ""; // idがない場合に備えて空文字にします。
                if (query != null) { // 追加情報がある場合だけidを探します。
                    for (String parameter : query.split("&")) { // 追加情報を項目ごとに分けます。
                        String[] pair = parameter.split("=", 2); // 項目を名前と値に分けます。
                        if (pair.length == 2 && pair[0].equals("id")) { // idという項目を見つけた場合です。
                            idText = URLDecoder.decode(pair[1], StandardCharsets.UTF_8); // idの値を読み取ります。
                        } // id項目の確認はここまでです。
                    } // 追加情報の確認はここまでです。
                } // 追加情報がある場合の処理はここまでです。
                try { // idが数字でない場合にもサーバーが止まらないようにします。
                    int id = Integer.parseInt(idText); // 文字列のidを整数に変換します。
                    synchronized (todos) { // Todoを削除してから一覧用リストも更新します。
                        try { // データベースからTodoを削除します。
                            deleteTodo(databasePath, id); // DELETE文で指定IDだけを削除します。
                            refreshTodos(todos, databasePath); // SELECT結果で画面用リストも更新します。
                        } catch (SQLException exception) { // 削除または再読み込みに失敗した場合です。
                            System.err.println("Todoの削除に失敗しました: " + exception.getMessage()); // 原因をターミナルに表示します。
                        } // 削除処理のエラー対応はここまでです。
                    } // データベースの削除処理はここまでです。
                } catch (IllegalArgumentException exception) { // idが空や数字以外など不正な場合です。
                    // 不正なidは無視し、一覧画面へ戻します。
                } // idの変換と削除はここまでです。
                exchange.getResponseHeaders().set("Location", "/"); // 処理後に戻る一覧画面を指定します。
                exchange.sendResponseHeaders(303, -1); // ブラウザに一覧画面へ移動するよう伝えます。
                exchange.close(); // このリクエストへの応答を閉じます。
                return; // 残りの応答処理を行わずに終了します。
            } else if (path.equals("/hello")) { // /helloにアクセスした場合です。
                String name = ""; // 名前がない場合もエラーにならないよう空文字にします。
                String query = exchange.getRequestURI().getRawQuery(); // URLの ? より後ろの情報を取得します。
                if (query != null) { // 追加情報がある場合だけ名前を調べます。
                    for (String parameter : query.split("&")) { // 追加情報を項目ごとに分けます。
                        String[] pair = parameter.split("=", 2); // 項目を名前と値に分けます。
                        if (pair.length == 2 && pair[0].equals("name")) { // name項目を見つけた場合です。
                            name = URLDecoder.decode(pair[1], StandardCharsets.UTF_8); // 名前をUTF-8で読み戻します。
                        } // name項目の確認はここまでです。
                    } // 追加情報の確認はここまでです。
                } // 追加情報がある場合の処理はここまでです。
                if (name.isEmpty()) { // 名前が入力されていない場合です。
                    message = "こんにちは"; // 名前なしのあいさつを返します。
                } else { // 名前が入力されている場合です。
                    message = "こんにちは、" + name + "さん！"; // 名前入りのあいさつを返します。
                } // 名前の有無による処理はここまでです。
            } else if (path.equals("/bye")) { // /byeにアクセスした場合です。
                message = "さようなら"; // お別れのあいさつを返します。
            } else { // 登録されていないパスや対応しない方法の場合です。
                status = 404; // ページが見つからないことを示します。
                message = "ページが見つかりません"; // エラー内容を返します。
            } // URLごとの振り分けはここまでです。

            byte[] response = message.getBytes(StandardCharsets.UTF_8); // 返事をUTF-8のデータに変換します。
            exchange.getResponseHeaders().set("Content-Type", contentType); // 返事の種類と文字コードを伝えます。
            exchange.sendResponseHeaders(status, response.length); // 応答番号とデータの長さを送ります。
            try (OutputStream output = exchange.getResponseBody()) { // ブラウザへの返事を書き込む準備をします。
                output.write(response); // 返事をブラウザへ送ります。
            } // 応答データを書き終えたら通信を閉じます。
        }); // URLごとの処理登録はここまでです。
        server.start(); // サーバーを起動してリクエストを待ちます。
        System.out.println("接続先: http://localhost:8081/"); // 接続先URLをターミナルに表示します。
    } // mainメソッドの終わりです。

    private static void initializeDatabase(Path databasePath) throws SQLException { // SQLiteに接続し、Todo用テーブルを準備します。
        String url = "jdbc:sqlite:" + databasePath.toAbsolutePath(); // プロジェクト内のDBファイルへ接続するURLを作ります。
        try (Connection connection = DriverManager.getConnection(url); // SQLiteデータベースへ接続します。
                PreparedStatement statement = connection.prepareStatement(
                        "CREATE TABLE IF NOT EXISTS todos (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0 CHECK (done IN (0, 1)), due_date TEXT)")) { // 新規DBには期限列も作ります。
            statement.execute(); // todosテーブルを作成または確認します。
            boolean hasDueDate = false; // 旧形式のDBに期限列があるか確認します。
            try (PreparedStatement columns = connection.prepareStatement("PRAGMA table_info(todos)");
                    ResultSet results = columns.executeQuery()) {
                while (results.next()) {
                    if (results.getString("name").equalsIgnoreCase("due_date")) {
                        hasDueDate = true;
                    }
                }
            }
            if (!hasDueDate) { // 未追加の場合だけ列を追加し、既存の行やIDを残します。
                try (PreparedStatement migration = connection.prepareStatement("ALTER TABLE todos ADD COLUMN due_date TEXT")) {
                    migration.executeUpdate(); // 既存Todoの期限はNULL（期限なし）になります。
                }
            }
        } // 接続とSQL文を自動的に閉じます。
    } // データベース初期化メソッドの終わりです。

    private static List<Todo> selectTodos(Path databasePath) throws SQLException { // データベースからTodo一覧を読み取ります。
        List<Todo> loadedTodos = new ArrayList<>(); // SELECT結果を保存するリストを作ります。
        String url = "jdbc:sqlite:" + databasePath.toAbsolutePath(); // SQLiteデータベースへの接続URLを作ります。
        String sql = "SELECT id, title, done, due_date FROM todos ORDER BY due_date IS NULL, due_date ASC, id ASC"; // 期限順、同日ならID順、期限なしは最後にします。
        try (Connection connection = DriverManager.getConnection(url); // SQLiteデータベースへ接続します。
                PreparedStatement statement = connection.prepareStatement(sql); // SELECT文を準備します。
                ResultSet results = statement.executeQuery()) { // SELECTを実行し、結果を受け取ります。
            while (results.next()) { // 結果の行を一件ずつ読み取ります。
                String dueDateText = results.getString("due_date"); // 保存した期限を読み取ります。
                Todo todo = new Todo(results.getInt("id"), results.getString("title"),
                        dueDateText == null ? null : LocalDate.parse(dueDateText)); // 期限なしも含めて復元します。
                todo.setDone(results.getInt("done") != 0); // DBの0または1を完了状態に設定します。
                loadedTodos.add(todo); // 読み取ったTodoをリストへ追加します。
            } // SELECT結果の読み取りはここまでです。
        } // 接続、SQL文、結果を自動的に閉じます。
        return loadedTodos; // 取得したTodoのリストを返します。
    } // Todo一覧取得メソッドの終わりです。

    private static void refreshTodos(List<Todo> todos, Path databasePath) throws SQLException { // Listをデータベースの最新状態に合わせます。
        List<Todo> latestTodos = selectTodos(databasePath); // SELECTで最新のTodo一覧を取得します。
        synchronized (todos) { // 表示中のリストを安全に置き換えます。
            todos.clear(); // 古い内容を消します。
            todos.addAll(latestTodos); // 最新の内容をリストへ入れます。
        } // Listの更新はここまでです。
    } // List更新メソッドの終わりです。

    private static void insertTodo(Path databasePath, String title, LocalDate dueDate) throws SQLException { // 新しいTodoと期限をデータベースへ登録します。
        String url = "jdbc:sqlite:" + databasePath.toAbsolutePath(); // SQLiteデータベースへの接続URLを作ります。
        String sql = "INSERT INTO todos (title, done, due_date) VALUES (?, 0, ?)"; // IDは自動採番し、期限も保存します。
        try (Connection connection = DriverManager.getConnection(url); // SQLiteデータベースへ接続します。
                PreparedStatement statement = connection.prepareStatement(sql)) { // INSERT文を準備します。
            statement.setString(1, title); // 1つ目の?にTodoの内容を安全に設定します。
            statement.setString(2, dueDate == null ? null : dueDate.toString()); // YYYY-MM-DD形式、またはSQLのNULLを保存します。
            statement.executeUpdate(); // INSERTを実行してTodoを追加します。
        } // 接続とSQL文を自動的に閉じます。
    } // Todo登録メソッドの終わりです。

    private static void updateTodo(Path databasePath, int id) throws SQLException { // 指定IDのTodoを完了状態に更新します。
        String url = "jdbc:sqlite:" + databasePath.toAbsolutePath(); // SQLiteデータベースへの接続URLを作ります。
        String sql = "UPDATE todos SET done = 1 WHERE id = ?"; // 指定IDの行だけを完了にするSQLです。
        try (Connection connection = DriverManager.getConnection(url); // SQLiteデータベースへ接続します。
                PreparedStatement statement = connection.prepareStatement(sql)) { // UPDATE文を準備します。
            statement.setInt(1, id); // 1つ目の?に対象TodoのIDを設定します。
            statement.executeUpdate(); // UPDATEを実行して完了状態を保存します。
        } // 接続とSQL文を自動的に閉じます。
    } // Todo更新メソッドの終わりです。

    private static void deleteTodo(Path databasePath, int id) throws SQLException { // 指定IDのTodoをデータベースから削除します。
        String url = "jdbc:sqlite:" + databasePath.toAbsolutePath(); // SQLiteデータベースへの接続URLを作ります。
        String sql = "DELETE FROM todos WHERE id = ?"; // 指定IDの行だけを削除するSQLです。
        try (Connection connection = DriverManager.getConnection(url); // SQLiteデータベースへ接続します。
                PreparedStatement statement = connection.prepareStatement(sql)) { // DELETE文を準備します。
            statement.setInt(1, id); // 1つ目の?に対象TodoのIDを設定します。
            statement.executeUpdate(); // DELETEを実行してTodoを削除します。
        } // 接続とSQL文を自動的に閉じます。
    } // Todo削除メソッドの終わりです。

    private static String toJson(List<Todo> todos) { // Todo一覧をJSON配列の文字列に変換します。
        StringBuilder json = new StringBuilder("["); // JSON配列の開始記号を追加します。
        for (int i = 0; i < todos.size(); i++) { // Todoを順番にJSONへ変換します。
            Todo todo = todos.get(i); // 現在変換するTodoを取得します。
            if (i > 0) { // 2件目以降かを確認します。
                json.append(','); // JSONの項目の間にカンマを入れます。
            } // カンマを入れる処理はここまでです。
            json.append("{\"id\":").append(todo.getId()); // idを数値としてJSONに追加します。
            json.append(",\"title\":\"").append(escapeJson(todo.getTitle())).append('"'); // titleをJSON用にエスケープして追加します。
            json.append(",\"done\":").append(todo.isDone()); // 既存のdone項目を維持します。
            json.append(",\"dueDate\":"); // 期限はYYYY-MM-DD形式、期限なしはJSONのnullを返します。
            if (todo.getDueDate() == null) {
                json.append("null");
            } else {
                json.append('"').append(todo.getDueDate()).append('"');
            }
            json.append('}');
        } // Todo一覧の変換はここまでです。
        json.append(']'); // JSON配列の終了記号を追加します。
        return json.toString(); // 完成したJSON文字列を返します。
    } // JSON作成メソッドの終わりです。

    private static String escapeJson(String value) { // JSON文字列内で特別な意味を持つ文字を安全に変換します。
        StringBuilder escaped = new StringBuilder(); // 変換後の文字列を入れる場所を作ります。
        for (int i = 0; i < value.length(); i++) { // 入力文字列を一文字ずつ調べます。
            char current = value.charAt(i); // 現在調べている文字を取得します。
            if (current == '"') { // ダブルクォートを見つけた場合です。
                escaped.append("\\\""); // JSON文字列の区切りと混同しないようにします。
            } else if (current == '\\') { // バックスラッシュを見つけた場合です。
                escaped.append("\\\\"); // JSONのエスケープ文字として扱われないようにします。
            } else if (current == '\n') { // 改行文字を見つけた場合です。
                escaped.append("\\n"); // JSONで使える改行の表記にします。
            } else if (current == '\r') { // 復帰文字を見つけた場合です。
                escaped.append("\\r"); // JSONで使える復帰の表記にします。
            } else if (current == '\t') { // タブ文字を見つけた場合です。
                escaped.append("\\t"); // JSONで使えるタブの表記にします。
            } else if (current == '\b') { // バックスペースを見つけた場合です。
                escaped.append("\\b"); // JSONで使えるバックスペースの表記にします。
            } else if (current == '\f') { // 改ページ文字を見つけた場合です。
                escaped.append("\\f"); // JSONで使える改ページの表記にします。
            } else if (current < 0x20) { // その他の制御文字を見つけた場合です。
                escaped.append(String.format("\\u%04x", (int) current)); // Unicode形式で表しJSONの規則に合わせます。
            } else { // 通常の文字や日本語の場合です。
                escaped.append(current); // 元の文字をそのまま残します。
            } // 文字ごとのエスケープ処理はここまでです。
        } // 入力文字列を調べる処理はここまでです。
        return escaped.toString(); // JSON用に変換した文字列を返します。
    } // JSONエスケープメソッドの終わりです。

    private static String createTodoPage(List<Todo> todos) { // Todo一覧を含むHTMLページを作ります。
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Tokyo")); // 一覧全体で同じ日本時間の今日を使います。
        String html = "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>Todoアプリ②</title><style>body{font-family:sans-serif;max-width:760px;margin:40px auto;padding:0 16px;color:#243044}.summary{background:#f2f6fb;padding:16px;border-radius:10px;margin:18px 0}.counts{display:flex;gap:22px;flex-wrap:wrap}.counts p{margin:4px 0}progress{width:100%;height:18px}li{padding:8px 0}</style></head><body>"; // 見やすい表示用のスタイルを含むHTMLページの土台を作ります。
        html = html + "<h1>Todoアプリ②</h1>"; // ページの見出しを追加します。
        int totalCount; // 登録されているTodoの件数を保存します。
        int doneCount = 0; // 完了したTodoの件数を数えます。
        int notDoneCount; // 未完了のTodoの件数を保存します。
        int completionRate; // 完了率をパーセントで保存します。
        synchronized (todos) { // 集計と表示の間にリストが変わらないようにします。
            totalCount = todos.size(); // リストの件数から登録件数を取得します。
            for (Todo todo : todos) { // リストからTodoを一件ずつ取り出します。
                if (todo.isDone()) { // Todoが完了状態か調べます。
                    doneCount++; // 完了件数を一つ増やします。
                } // 完了状態の確認はここまでです。
            } // 完了件数の集計はここまでです。
            notDoneCount = totalCount - doneCount; // 登録件数から完了件数を引いて未完了件数を出します。
            if (totalCount == 0) { // Todoがまだ一件もない場合です。
                completionRate = 0; // 0で割らないよう完了率を0%にします。
            } else { // Todoが一件以上ある場合です。
                completionRate = (int) Math.round(doneCount * 100.0 / totalCount); // 完了件数の割合を四捨五入してパーセントにします。
            } // 完了率の計算はここまでです。
            html = html + "<section class=\"summary\"><h2>進捗状況</h2><div class=\"counts\"><p>登録件数: " + totalCount
                    + "件</p><p>完了: " + doneCount + "件</p><p>未完了: " + notDoneCount + "件</p></div><p>完了率: "
                    + completionRate + "%</p><progress max=\"100\" value=\"" + completionRate + "\">" + completionRate
                    + "%</progress></section>"; // 件数、完了率、進捗バーを一覧の上部に表示します。
        } // 集計結果の表示準備はここまでです。
        html = html
                + "<form action=\"/add\" method=\"post\"><label>Todo: <input type=\"text\" name=\"todo\"></label> <label>期限: <input type=\"date\" name=\"dueDate\" min=\"0001-01-01\" max=\"9999-12-31\"></label><button type=\"submit\">追加</button></form>"; // 任意入力の期限欄を追加します。
        html = html + "<ul>"; // Todo一覧の開始タグを追加します。
        synchronized (todos) { // 追加処理と同時にならないよう一覧を安全に読みます。
            for (Todo todo : todos) { // リストからTodoオブジェクトを一件ずつ取り出します。
                String state = todo.isDone() ? "完了" : "未完了"; // 完了状態を日本語で表示します。
                String titleStyle = todo.isDone() ? "text-decoration: line-through;" : ""; // 完了済みなら内容に取り消し線を付けます。
                html = html + "<li>ID: " + todo.getId() + " / <span style=\"" + titleStyle + "\">"
                        + escapeHtml(todo.getTitle()) + "</span> / 状態: " + state
                        + " / 期限: " + formatDueDate(todo.getDueDate(), today); // 期限と残り日数も表示します。
                if (!todo.isDone()) { // 未完了のTodoにだけ完了ボタンを表示します。
                    html = html
                            + " <form action=\"/done\" method=\"get\" style=\"display:inline\"><input type=\"hidden\" name=\"id\" value=\""
                            + todo.getId() + "\"><button type=\"submit\">完了</button></form>"; // idを付けて完了処理を呼ぶボタンを作ります。
                } // 完了ボタンを表示する処理はここまでです。
                html = html
                        + " <form action=\"/delete\" method=\"get\" style=\"display:inline\"><input type=\"hidden\" name=\"id\" value=\""
                        + todo.getId() + "\"><button type=\"submit\">削除</button></form>"; // idを付けて削除処理を呼ぶボタンを作ります。
                html = html + "</li>"; // Todo項目を閉じます。
            } // すべてのTodoを表示する処理はここまでです。
        } // Todo一覧の読み取りはここまでです。
        html = html + "</ul></body></html>"; // HTMLページを閉じます。
        return html; // 完成したHTMLページを呼び出し元へ返します。
    } // ページ作成メソッドの終わりです。

    private static String formatDueDate(LocalDate dueDate, LocalDate today) { // 日付と残り日数を日本語で表示します。
        if (dueDate == null) {
            return "期限なし";
        }
        long days = ChronoUnit.DAYS.between(today, dueDate); // 月末・年末・うるう年を含めた日数差です。
        String remaining = days == 0 ? "本日" : days > 0 ? "あと" + days + "日" : -days + "日超過";
        return dueDate.getMonthValue() + "月" + dueDate.getDayOfMonth() + "日（" + remaining + "）";
    }

    private static String escapeHtml(String value) { // 入力文字列をHTMLとして安全に表示できる形へ変換します。
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
                .replace("'", "&#39;"); // HTMLタグなどとして解釈される文字を置き換えます。
    } // HTMLエスケープメソッドの終わりです。

    private static class Todo { // Todo一件の情報をひとまとめにするクラスです。
        private final int id; // Todoを区別する番号を保存します。
        private final String title; // Todoの内容を保存します。
        private final LocalDate dueDate; // 期限を保存し、期限なしはnullにします。
        private boolean done; // 完了か未完了かを保存します。

        public Todo(int id, String title, LocalDate dueDate) { // 内容と期限からTodoオブジェクトを作ります。
            this.id = id; // 引数の番号をこのTodoに設定します。
            this.title = title; // 引数の内容をこのTodoに設定します。
            this.dueDate = dueDate; // 引数の期限をこのTodoに設定します。
            this.done = false; // 登録直後は未完了にします。
        } // コンストラクタの終わりです。

        public int getId() { // Todoの識別番号を返します。
            return id; // 保存している番号を返します。
        } // getIdメソッドの終わりです。

        public String getTitle() { // Todoの内容を返します。
            return title; // 保存している内容を返します。
        } // getTitleメソッドの終わりです。

        public boolean isDone() { // Todoが完了済みかどうかを返します。
            return done; // 保存している完了状態を返します。
        } // isDoneメソッドの終わりです。

        public LocalDate getDueDate() { // Todoの期限を返します。
            return dueDate;
        }

        public void setDone(boolean done) { // Todoの完了状態を設定します。
            this.done = done; // 指定された状態を保存します。
        } // setDoneメソッドの終わりです。
    } // Todoクラスの終わりです。
} // Appクラスの終わりです。
