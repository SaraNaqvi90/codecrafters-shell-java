import java.util.Scanner;
import java.io.File;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;

public class Main {

    public static void main(String[] args) throws Exception {

        Scanner scanner = new Scanner(System.in);
        File currentDirectory = new File(".").getCanonicalFile();

        while (true) {

            System.out.print("$ ");

            String input = scanner.nextLine();

            // exit
            if (input.equals("exit")) {
                break;
            }

            // echo
            if (input.startsWith("echo ")) {
                System.out.println(input.substring(5));
                continue;
            }

            // pwd
            if (input.equals("pwd")) {
                System.out.println(currentDirectory.getPath());
                continue;
            }

            // cd
            if (input.startsWith("cd ")) {
                String directory = input.substring(3);
                File target;

                if (directory.equals("~")) {
                    target = new File(System.getenv("HOME"));
                } else {
                    target = new File(directory);
                }

                if (!target.isAbsolute()) {
                    target = new File(currentDirectory, directory);
                }

                if (target.isDirectory()) {
                    currentDirectory = target.getCanonicalFile();
                } else {
                    System.out.println("cd: " + directory + ": No such file or directory");
                }
                continue;
            }

            // type
            if (input.startsWith("type ")) {

                String command = input.substring(5);

                if (command.equals("echo")
                        || command.equals("exit")
                        || command.equals("type")
                        || command.equals("pwd")
                        || command.equals("cd")) {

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

                    if (!found) {
                        System.out.println(command + ": not found");
                    }
                }

                continue;
            }

            // run external program
            String[] parts = input.split(" ");
            String command = parts[0];

            String path = System.getenv("PATH");
            String[] folders = path.split(File.pathSeparator);

            boolean found = false;

            for (int i = 0; i < folders.length; i++) {

                File file = new File(folders[i], command);

                if (file.exists() && file.canExecute()) {

                    ArrayList<String> cmd = new ArrayList<>();

                    for (int j = 0; j < parts.length; j++) {
                        cmd.add(parts[j]);
                    }

                    ProcessBuilder pb = new ProcessBuilder(cmd);
                    pb.directory(currentDirectory);

                    Process process = pb.start();

                    BufferedReader br =
                            new BufferedReader(
                                    new InputStreamReader(process.getInputStream()));

                    String line;

                    while ((line = br.readLine()) != null) {
                        System.out.println(line);
                    }

                    found = true;
                    break;
                }
            }

            if (found) {
                continue;
            }

            System.out.println(input + ": command not found");
        }
    }
}
