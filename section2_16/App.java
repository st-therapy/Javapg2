package section2_16; // このクラスがsection2_16というグループに属することを示します。

import com.sun.net.httpserver.HttpServer; // Java標準の簡単なWebサーバーを使います。
import java.io.IOException; // 通信中に起きるエラーを扱います。
import java.io.OutputStream; // ブラウザへ返すデータを書き込みます。
import java.net.InetSocketAddress; // サーバーのポート番号を指定します。
import java.net.URLDecoder; // URLに含まれる名前を読みやすい文字に戻します。
import java.nio.charset.StandardCharsets; // 文字をUTF-8形式に変換します。

public class App { // Webサーバーを起動するクラスです。
    public static void main(String[] args) throws IOException { // プログラムの開始地点です。
        HttpServer server = HttpServer.create(new InetSocketAddress(8081), 0); // 8081番ポートでサーバーを作ります。
        server.createContext("/", exchange -> { // どのURLへのアクセスにも応答する処理を登録します。
            String path = exchange.getRequestURI().getPath(); // URLの ? より前にあるパスを取得します。
            String query = exchange.getRequestURI().getRawQuery(); // URLの ? より後ろにある追加情報を取得します。
            String name = ""; // 名前がない場合は空文字のままにしてエラーを防ぎます。
            if (query != null) { // ? より後ろの情報がある場合だけ名前を探します。
                for (String parameter : query.split("&")) { // 追加情報を項目ごとに分けて調べます。
                    String[] pair = parameter.split("=", 2); // 項目を名前と値に分けます。
                    if (pair.length == 2 && pair[0].equals("name")) { // nameという項目に値があれば取り出します。
                        name = URLDecoder.decode(pair[1], StandardCharsets.UTF_8); // URL形式の名前をUTF-8で読み戻します。
                    } // name項目かどうかの確認はここまでです。
                } // 追加情報の確認はここまでです。
            } // 追加情報がある場合の処理はここまでです。
            int status = 200; // まず正常応答の番号を設定します。
            String message; // URLに応じて返すメッセージを入れます。
            if (path.equals("/hello")) { // パスが /hello と同じか調べます。
                if (name.isEmpty()) { // 名前が入力されていない場合を調べます。
                    message = "こんにちは"; // 名前なしのあいさつを返します。
                } else { // 名前が入力されている場合です。
                    message = "こんにちは、" + name + "さん！"; // 名前を付けたあいさつを返します。
                } // 名前の有無による処理はここまでです。
            } else if (path.equals("/bye")) { // パスが /bye と同じか調べます。
                message = "さようなら"; // お別れのメッセージを返します。
            } else { // 登録されていないパスの場合です。
                status = 404; // 見つからないことを示す応答番号にします。
                message = "ページが見つかりません"; // 未登録パス用のメッセージを返します。
            } // パスによる振り分けはここまでです。
            byte[] response = message.getBytes(StandardCharsets.UTF_8); // 返事をUTF-8のバイト列にします。
            exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8"); // 返事がUTF-8の日本語だとブラウザに伝えます。
            exchange.sendResponseHeaders(status, response.length); // 応答番号と返事の長さを伝えます。
            try (OutputStream output = exchange.getResponseBody()) { // ブラウザへの返事を書き込む準備をします。
                output.write(response); // ブラウザへメッセージを送ります。
            } // 返事を書き終えたら通信を閉じます。
        }); // URLへの応答処理の登録はここまでです。
        server.start(); // サーバーを起動してリクエストを待ち始めます。
        System.out.println("接続先: http://localhost:8081/"); // 起動したサーバーのURLを表示します。
    } // mainメソッドの終わりです。
} // Appクラスの終わりです。
