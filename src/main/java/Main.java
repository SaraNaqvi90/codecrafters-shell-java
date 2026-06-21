import java.util.Scanner;
import java.io.File;

public class Main {
    public static void main(String[] args) throws Exception {

        Scanner scanner = new Scanner(System.in);

        while (true) {
            System.out.print("$ ");

            String input = scanner.nextLine();

            if (input.equals("exit")) {
                break;
            }

            if (input.startsWith("echo ")) {
                System.out.println(input.substring(5));
                continue;
            }

            if (input.startsWith("type ")) {

                String command = input.substring(5);

                if (command.equals("echo")
                        || command.equals("exit")
                        || command.equals("type")) {

                    System.out.println(command + " is a shell builtin");
                } else {

                    String path = System.getenv("PATH");

                    String[] folders = path.split(File.pathSeparator);

                    boolean found = false;

                    for (int i = 0; i < folders.length; i++) {

                        File file = new File(folders[i], command);

                        if (file.exists() && file.canExecute()) {
                            System.out.println(command + " is " + file.getAbsolutePath());
                            found = true;
                            break;
                        }
                    }

                    if (found == false) {
                        System.out.println(command + ": not found");
                    }
                }

                continue;
            }

            System.out.println(input + ": command not found");
        }
    }
}