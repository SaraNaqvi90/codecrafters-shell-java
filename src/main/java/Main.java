import java.util.Scanner;
import java.io.File;
import java.io.BufferedReader;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

public class Main {

    private static class BackgroundJob {
        int jobNumber;
        Process process;
        String command;

        BackgroundJob(int jobNumber, Process process, String command) {
            this.jobNumber = jobNumber;
            this.process = process;
            this.command = command;
        }
    }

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

    private static void touchFile(String fileName) throws Exception {
        if (fileName != null) {
            FileWriter writer = new FileWriter(fileName, true);
            writer.close();
        }
    }

    private static String commandWithoutAmpersand(String command) {
        command = command.trim();

        if (command.endsWith("&")) {
            command = command.substring(0, command.length() - 1).trim();
        }

        return command;
    }

    private static String jobMarker(BackgroundJob job, ArrayList<BackgroundJob> backgroundJobs) {
        int currentJobNumber = -1;
        int previousJobNumber = -1;

        for (BackgroundJob backgroundJob : backgroundJobs) {
            if (backgroundJob.jobNumber > currentJobNumber) {
                previousJobNumber = currentJobNumber;
                currentJobNumber = backgroundJob.jobNumber;
            } else if (backgroundJob.jobNumber > previousJobNumber) {
                previousJobNumber = backgroundJob.jobNumber;
            }
        }

        if (job.jobNumber == currentJobNumber) {
            return "+";
        }

        if (job.jobNumber == previousJobNumber) {
            return "-";
        }

        return " ";
    }

    private static void showJobs(ArrayList<BackgroundJob> backgroundJobs,
                                 boolean showRunningJobs,
                                 String outputFile,
                                 boolean appendOutput) throws Exception {
        ArrayList<BackgroundJob> finishedJobs = new ArrayList<>();

        for (BackgroundJob job : backgroundJobs) {
            String marker = jobMarker(job, backgroundJobs);
            String status;
            String commandText;

            job.process.waitFor(20, TimeUnit.MILLISECONDS);

            if (job.process.isAlive()) {
                if (!showRunningJobs) {
                    continue;
                }

                status = String.format("%-24s", "Running");
                commandText = job.command;
            } else {
                job.process.exitValue();
                status = String.format("%-24s", "Done");
                commandText = commandWithoutAmpersand(job.command);
                finishedJobs.add(job);
            }

            printLine("[" + job.jobNumber + "]" + marker + "  " + status + commandText,
                    outputFile,
                    appendOutput);
        }

        backgroundJobs.removeAll(finishedJobs);
    }

    private static int nextJobNumber(ArrayList<BackgroundJob> backgroundJobs) {
        int highestJobNumber = 0;

        for (BackgroundJob job : backgroundJobs) {
            if (job.jobNumber > highestJobNumber) {
                highestJobNumber = job.jobNumber;
            }
        }

        return highestJobNumber + 1;
    }

    private static boolean isBuiltin(String command) {
        return command.equals("echo")
                || command.equals("exit")
                || command.equals("type")
                || command.equals("pwd")
                || command.equals("cd")
                || command.equals("jobs");
    }

    private static String builtinOutput(ArrayList<String> arguments, File currentDirectory) {
        String command = arguments.get(0);

        if (command.equals("echo")) {
            return String.join(" ", arguments.subList(1, arguments.size())) + "\n";
        }

        if (command.equals("pwd")) {
            return currentDirectory.getPath() + "\n";
        }

        if (command.equals("type") && arguments.size() > 1) {
            String name = arguments.get(1);

            if (isBuiltin(name)) {
                return name + " is a shell builtin\n";
            }

            String path = System.getenv("PATH");
            String[] folders = path.split(File.pathSeparator);

            for (int i = 0; i < folders.length; i++) {
                File file = new File(folders[i], name);

                if (file.exists() && file.canExecute()) {
                    return name + " is " + file.getAbsolutePath() + "\n";
                }
            }

            return name + ": not found\n";
        }

        return "";
    }

    private static String externalOutput(ArrayList<String> arguments,
                                         String input,
                                         File currentDirectory) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(arguments);
        pb.directory(currentDirectory);
        pb.redirectError(ProcessBuilder.Redirect.INHERIT);

        Process process = pb.start();

        if (input != null) {
            process.getOutputStream().write(input.getBytes());
        }

        process.getOutputStream().close();

        BufferedReader br =
                new BufferedReader(
                        new InputStreamReader(process.getInputStream()));

        StringBuilder output = new StringBuilder();
        String line;

        while ((line = br.readLine()) != null) {
            output.append(line).append("\n");
        }

        process.waitFor();

        return output.toString();
    }

    private static ArrayList<ArrayList<String>> splitPipeline(ArrayList<String> arguments) {
        ArrayList<ArrayList<String>> commands = new ArrayList<>();
        ArrayList<String> currentCommand = new ArrayList<>();

        for (String argument : arguments) {
            if (argument.equals("|")) {
                commands.add(currentCommand);
                currentCommand = new ArrayList<>();
            } else {
                currentCommand.add(argument);
            }
        }

        commands.add(currentCommand);
        return commands;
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
        ArrayList<BackgroundJob> backgroundJobs = new ArrayList<>();

        while (true) {

            showJobs(backgroundJobs, false, null, false);
            System.out.print("$ ");

            String input = scanner.nextLine();
            ArrayList<String> arguments = parseArguments(input);

            if (arguments.isEmpty()) {
                continue;
            }

            String outputFile = null;
            String errorFile = null;
            boolean appendOutput = false;
            boolean appendError = false;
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

                if (argument.equals("2>>") && i + 1 < arguments.size()) {
                    errorFile = arguments.get(i + 1);
                    appendError = true;
                    break;
                }

                commandArguments.add(argument);
            }

            arguments = commandArguments;

            boolean runInBackground = false;

            if (!arguments.isEmpty() && arguments.get(arguments.size() - 1).equals("&")) {
                runInBackground = true;
                arguments.remove(arguments.size() - 1);
            }

            // pipeline with two commands, like: cat file | wc
            int pipeIndex = arguments.indexOf("|");

            if (pipeIndex > 0 && pipeIndex < arguments.size() - 1) {
                ArrayList<ArrayList<String>> pipelineCommands = splitPipeline(arguments);
                boolean hasBuiltin = false;

                for (ArrayList<String> pipelineCommand : pipelineCommands) {
                    if (!pipelineCommand.isEmpty() && isBuiltin(pipelineCommand.get(0))) {
                        hasBuiltin = true;
                    }
                }

                if (hasBuiltin) {
                    String pipelineOutput = null;

                    for (ArrayList<String> pipelineCommand : pipelineCommands) {
                        if (pipelineCommand.isEmpty()) {
                            continue;
                        }

                        if (isBuiltin(pipelineCommand.get(0))) {
                            pipelineOutput = builtinOutput(pipelineCommand, currentDirectory);
                        } else {
                            pipelineOutput = externalOutput(pipelineCommand,
                                    pipelineOutput,
                                    currentDirectory);
                        }
                    }

                    if (pipelineOutput != null) {
                        System.out.print(pipelineOutput);
                    }

                    continue;
                }

                if (pipelineCommands.size() > 2) {
                    String pipelineOutput = null;

                    for (ArrayList<String> pipelineCommand : pipelineCommands) {
                        pipelineOutput = externalOutput(pipelineCommand,
                                pipelineOutput,
                                currentDirectory);
                    }

                    if (pipelineOutput != null) {
                        System.out.print(pipelineOutput);
                    }

                    continue;
                }

                ArrayList<String> firstCommand = pipelineCommands.get(0);
                ArrayList<String> secondCommand = pipelineCommands.get(1);

                ProcessBuilder firstBuilder = new ProcessBuilder(firstCommand);
                ProcessBuilder secondBuilder = new ProcessBuilder(secondCommand);

                firstBuilder.directory(currentDirectory);
                secondBuilder.directory(currentDirectory);

                firstBuilder.redirectError(ProcessBuilder.Redirect.INHERIT);
                secondBuilder.redirectError(ProcessBuilder.Redirect.INHERIT);

                Process firstProcess = firstBuilder.start();
                Process secondProcess = secondBuilder.start();

                Thread pipeThread = new Thread(() -> {
                    try {
                        byte[] buffer = new byte[1024];
                        int bytesRead;

                        while ((bytesRead = firstProcess.getInputStream().read(buffer)) != -1) {
                            secondProcess.getOutputStream().write(buffer, 0, bytesRead);
                            secondProcess.getOutputStream().flush();
                        }
                    } catch (Exception e) {
                        // The right command may close early, for example: tail -f file | head -n 5
                    } finally {
                        try {
                            secondProcess.getOutputStream().close();
                        } catch (Exception e) {
                            // Nothing else to do here.
                        }
                    }
                });

                pipeThread.start();

                BufferedReader br =
                        new BufferedReader(
                                new InputStreamReader(secondProcess.getInputStream()));

                String line;

                while ((line = br.readLine()) != null) {
                    printLine(line, outputFile, appendOutput);
                }

                secondProcess.waitFor();
                firstProcess.destroy();
                pipeThread.join(100);

                continue;
            }

            // exit
            if (input.equals("exit")) {
                break;
            }

            // echo
            if (!arguments.isEmpty() && arguments.get(0).equals("echo")) {
                if (appendError) {
                    touchFile(errorFile);
                } else {
                    createEmptyFile(errorFile);
                }
                printLine(String.join(" ", arguments.subList(1, arguments.size())), outputFile, appendOutput);
                continue;
            }

            // pwd
            if (input.equals("pwd")) {
                if (appendError) {
                    touchFile(errorFile);
                } else {
                    createEmptyFile(errorFile);
                }
                printLine(currentDirectory.getPath(), outputFile, appendOutput);
                continue;
            }

            // jobs
            if (!arguments.isEmpty() && arguments.get(0).equals("jobs")) {
                if (appendError) {
                    touchFile(errorFile);
                } else {
                    createEmptyFile(errorFile);
                }

                showJobs(backgroundJobs, true, outputFile, appendOutput);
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
                        || command.equals("cd")
                        || command.equals("jobs")) {

                    if (appendError) {
                        touchFile(errorFile);
                    } else {
                        createEmptyFile(errorFile);
                    }
                    printLine(command + " is a shell builtin", outputFile, appendOutput);
                } else {

                    String path = System.getenv("PATH");
                    String[] folders = path.split(File.pathSeparator);

                    boolean found = false;

                    for (int i = 0; i < folders.length; i++) {

                        File file = new File(folders[i], command);

                        if (file.exists() && file.canExecute()) {
                            if (appendError) {
                                touchFile(errorFile);
                            } else {
                                createEmptyFile(errorFile);
                            }
                            printLine(command + " is " + file.getAbsolutePath(), outputFile, appendOutput);
                            found = true;
                            break;
                        }
                    }

                    if (!found) {
                        if (appendError) {
                            touchFile(errorFile);
                        } else {
                            createEmptyFile(errorFile);
                        }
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
                        if (appendError) {
                            pb.redirectError(ProcessBuilder.Redirect.appendTo(new File(errorFile)));
                        } else {
                            pb.redirectError(new File(errorFile));
                        }
                    } else {
                        pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                    }

                    if (outputFile != null) {
                        if (appendOutput) {
                            pb.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(outputFile)));
                        } else {
                            pb.redirectOutput(new File(outputFile));
                        }
                    } else if (runInBackground) {
                        pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                    }

                    Process process = pb.start();

                    if (runInBackground) {
                        int jobNumber = nextJobNumber(backgroundJobs);

                        backgroundJobs.add(new BackgroundJob(jobNumber, process, input));
                        System.out.println("[" + jobNumber + "] " + process.pid());
                        found = true;
                        break;
                    }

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
