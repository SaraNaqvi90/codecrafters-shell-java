import java.util.Scanner;
import java.io.File;
import java.io.BufferedReader;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.InputStreamReader;
import java.util.ArrayList;

public class Main {

    private static void printLine(String text, String outputFile, boolean appendOutput) throws Exception {
        if (outputFile == null) {
            System.out.println(text);
        } else {
            PrintWriter writer = new PrintWriter(new FileWriter(outputFile, appendOutput));
            writer.println(text);
            writer.close();
        }
    }

    private static void createEmptyFile(String fileName) throws Exception {
        if (fileName != null) {
            PrintWriter writer = new PrintWriter(fileName);
            writer.close();
        }
    }

    private static ArrayList<String> parseArguments(String input) {
        ArrayList<String> arguments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean insideSingleQuotes = false;
        boolean insideDoubleQuotes = false;

        for (int i = 0; i < input.length(); i++) {
            char character = input.charAt(i);

            if (character == '\\' && insideSingleQuotes) {
                current.append(character);
            } else if (character == '\\' && insideDoubleQuotes && i + 1 < input.length()) {
                char nextCharacter = input.charAt(i + 1);

                if (nextCharacter == '"'
                        || nextCharacter == '\\'
                        || nextCharacter == '$'
                        || nextCharacter == '`') {
                    current.append(nextCharacter);
                    i++;
                } else {
                    current.append(character);
                }
            } else if (character == '\\' && !insideDoubleQuotes
                    && i + 1 < input.length()) {
                current.append(input.charAt(i + 1));
                i++;
            } else if (character == '\'' && !insideDoubleQuotes) {
                insideSingleQuotes = !insideSingleQuotes;
            } else if (character == '"' && !insideSingleQuotes) {
                insideDoubleQuotes = !insideDoubleQuotes;
            } else if (Character.isWhitespace(character)
                    && !insideSingleQuotes
                    && !insideDoubleQuotes) {
                if (current.length() > 0) {
                    arguments.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(character);
            }
        }

        if (current.length() > 0) {
            arguments.add(current.toString());
        }

        return arguments;
    }

    public static void main(String[] args) throws Exception {

        Scanner scanner = new Scanner(System.in);
        File currentDirectory = new File(".").getCanonicalFile();

        while (true) {

            System.out.print("$ ");

            String input = scanner.nextLine();
            ArrayList<String> arguments = parseArguments(input);

            if (arguments.isEmpty()) {
                continue;
            }

            String outputFile = null;
            String errorFile = null;
            boolean appendOutput = false;
            ArrayList<String> commandArguments = new ArrayList<>();

            for (int i = 0; i < arguments.size(); i++) {
                String argument = arguments.get(i);

                if ((argument.equals(">") || argument.equals("1>"))
                        && i + 1 < arguments.size()) {
                    outputFile = arguments.get(i + 1);
                    break;
                }

                if ((argument.equals(">>") || argument.equals("1>>"))
                        && i + 1 < arguments.size()) {
                    outputFile = arguments.get(i + 1);
                    appendOutput = true;
                    break;
                }

                if (argument.equals("2>") && i + 1 < arguments.size()) {
                    errorFile = arguments.get(i + 1);
                    break;
                }

                commandArguments.add(argument);
            }

            arguments = commandArguments;

            // exit
            if (input.equals("exit")) {
                break;
            }

            // echo
            if (!arguments.isEmpty() && arguments.get(0).equals("echo")) {
                createEmptyFile(errorFile);
                printLine(String.join(" ", arguments.subList(1, arguments.size())), outputFile, appendOutput);
                continue;
            }

            // pwd
            if (input.equals("pwd")) {
                createEmptyFile(errorFile);
                printLine(currentDirectory.getPath(), outputFile, appendOutput);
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

                    createEmptyFile(errorFile);
                    printLine(command + " is a shell builtin", outputFile, appendOutput);
                } else {

                    String path = System.getenv("PATH");
                    String[] folders = path.split(File.pathSeparator);

                    boolean found = false;

                    for (int i = 0; i < folders.length; i++) {

                        File file = new File(folders[i], command);

                        if (file.exists() && file.canExecute()) {
                            createEmptyFile(errorFile);
                            printLine(command + " is " + file.getAbsolutePath(), outputFile, appendOutput);
                            found = true;
                            break;
                        }
                    }

                    if (!found) {
                        createEmptyFile(errorFile);
                        printLine(command + ": not found", outputFile, appendOutput);
                    }
                }

                continue;
            }

            // run external program
            // The command name is already unquoted by parseArguments().
            String command = arguments.get(0);

            String path = System.getenv("PATH");
            String[] folders = path.split(File.pathSeparator);

            boolean found = false;

            for (int i = 0; i < folders.length; i++) {

                File file = new File(folders[i], command);

                if (file.exists() && file.canExecute()) {

                    ArrayList<String> cmd = new ArrayList<>();

                    cmd.addAll(arguments);

                    ProcessBuilder pb = new ProcessBuilder(cmd);
                    pb.directory(currentDirectory);

                    if (errorFile != null) {
                        pb.redirectError(new File(errorFile));
                    } else {
                        pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                    }

                    if (outputFile != null) {
                        if (appendOutput) {
                            pb.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(outputFile)));
                        } else {
                            pb.redirectOutput(new File(outputFile));
                        }
                    }

                    Process process = pb.start();

                    if (outputFile == null) {
                        BufferedReader br =
                                new BufferedReader(
                                        new InputStreamReader(process.getInputStream()));

                        String line;

                        while ((line = br.readLine()) != null) {
                            System.out.println(line);
                        }
                    }

                    process.waitFor();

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
