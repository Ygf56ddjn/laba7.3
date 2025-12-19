import java.io.*;
import java.net.URL;
import java.nio.channels.Channels;
import java.nio.channels.ReadableByteChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.*;

public class ParallelDownloaderNoJLayer {
    
    private static final String INPUT_FILE = "download_links.txt";
    
    public static void main(String[] args) {
        System.out.println("=== ПАРАЛЛЕЛЬНОЕ СКАЧИВАНИЕ ИЗОБРАЖЕНИЯ И MP3 ===");
        System.out.println("Читаем ссылки из файла: " + INPUT_FILE + "\n");
        
        try {

            List<DownloadTask> tasks = readDownloadTasks(INPUT_FILE);
            
            if (tasks.size() != 2) {
                System.out.println("Ошибка: в файле должно быть 2 строки (изображение и mp3)");
                System.out.println("Найдено строк: " + tasks.size());
                return;
            }
            
            System.out.println("Найдены задачи для скачивания:");
            for (int i = 0; i < tasks.size(); i++) {
                DownloadTask task = tasks.get(i);
                System.out.println((i + 1) + ". " + task.type + " -> " + task.savePath);
            }
            

            System.out.println("\nНачинаем параллельное скачивание...");
            ExecutorService executor = Executors.newFixedThreadPool(2);
            List<Future<DownloadResult>> futures = new ArrayList<>();
            
            for (DownloadTask task : tasks) {
                Callable<DownloadResult> downloadCallable = () -> {
                    System.out.println("Начинаю загрузку " + task.type + "...");
                    return downloadFile(task);
                };
                futures.add(executor.submit(downloadCallable));
            }
            

            List<DownloadResult> results = new ArrayList<>();
            for (Future<DownloadResult> future : futures) {
                try {
                    DownloadResult result = future.get();
                    results.add(result);
                    if (result.success) {
                        System.out.println("✓ " + result.fileType + " скачан успешно!");
                    } else {
                        System.out.println("✗ Ошибка скачивания " + result.fileType + 
                                         ": " + result.errorMessage);
                    }
                } catch (Exception e) {
                    System.err.println("Ошибка при скачивании: " + e.getMessage());
                }
            }
            
            executor.shutdown();
            executor.awaitTermination(1, TimeUnit.MINUTES);
            

            System.out.println("\n=== РЕЗУЛЬТАТЫ СКАЧИВАНИЯ ===");
            int successful = 0;
            for (DownloadResult result : results) {
                if (result.success) {
                    successful++;
                    System.out.println("✓ Успешно: " + result.fileType + 
                                     " -> " + result.savePath + 
                                     " (" + result.fileSize / 1024 + " KB)");
                } else {
                    System.out.println("✗ Ошибка: " + result.fileType + 
                                     " - " + result.errorMessage);
                }
            }
            
            System.out.println("\nУспешно скачано: " + successful + " из " + results.size());
            

            for (DownloadResult result : results) {
                if ("mp3-файл".equals(result.fileType) && result.success) {
                    System.out.println("\n=== MP3 ФАЙЛ ГОТОВ ===");
                    System.out.println("Файл: " + result.savePath);
                    System.out.println("Размер: " + result.fileSize / 1024 + " KB");
                    System.out.println("Для воспроизведения используйте любой медиаплеер.");
                }
            }
            

            System.out.println("\n=== ПРОГРАММА ЗАВЕРШЕНА ===");
            System.out.println("Нажмите Enter для выхода...");
            new Scanner(System.in).nextLine();
            
        } catch (Exception e) {
            System.err.println("Ошибка в работе программы: " + e.getMessage());
            e.printStackTrace();
        }
    }
    

    private static List<DownloadTask> readDownloadTasks(String filename) throws IOException {
        List<DownloadTask> tasks = new ArrayList<>();
        
        File file = new File(filename);
        if (!file.exists()) {

            createSampleFile(filename);
            System.out.println("Создан пример файла " + filename);
            System.out.println("Отредактируйте его и запустите программу снова");
            System.exit(0);
        }
        
        try (BufferedReader reader = new BufferedReader(new FileReader(filename))) {
            String line;
            int lineNum = 0;
            
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                
                String[] parts = line.split("\\s+", 2);
                if (parts.length != 2) {
                    System.err.println("Ошибка в строке " + (lineNum + 1) + 
                                     ": неверный формат. Ожидается: <URL> <путь>");
                    continue;
                }
                
                String url = parts[0];
                String savePath = parts[1];
                String type = (lineNum == 0) ? "изображение" : "mp3-файл";
                
                tasks.add(new DownloadTask(url, savePath, type));
                lineNum++;
                
                if (lineNum >= 2) break;
            }
        }
        
        return tasks;
    }
    

    private static void createSampleFile(String filename) throws IOException {
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(filename))) {
            writer.write("# Файл с ссылками для скачивания");
            writer.newLine();
            writer.write("# Формат: <URL> <путь_сохранения>");
            writer.newLine();
            writer.write("# Первая строка - изображение, вторая - mp3 файл");
            writer.newLine();
            writer.newLine();
            writer.write("# Пример для изображения (замените на реальную ссылку):");
            writer.newLine();
            writer.write("https://images.unsplash.com/photo-1506905925346-21bda4d32df4 ./downloads/image.jpg");
            writer.newLine();
            writer.write("# Пример для mp3 (замените на реальную ссылку):");
            writer.newLine();
            writer.write("https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3 ./downloads/song.mp3");
            writer.newLine();
        }
    }
    

    private static DownloadResult downloadFile(DownloadTask task) {
        DownloadResult result = new DownloadResult();
        result.fileType = task.type;
        result.savePath = task.savePath;
        
        try {

            File outputFile = new File(task.savePath);
            File parentDir = outputFile.getParentFile();
            if (parentDir != null && !parentDir.exists()) {
                parentDir.mkdirs();
            }
            
            long startTime = System.currentTimeMillis();
            
            URL url = new URL(task.url);
            try (ReadableByteChannel channel = Channels.newChannel(url.openStream());
                 FileOutputStream outputStream = new FileOutputStream(task.savePath)) {
                
                outputStream.getChannel().transferFrom(channel, 0, Long.MAX_VALUE);
                
                long endTime = System.currentTimeMillis();
                long fileSize = outputFile.length();
                
                result.success = true;
                result.fileSize = fileSize;
                result.downloadTime = endTime - startTime;
                
            }
            
        } catch (IOException e) {
            result.success = false;
            result.errorMessage = e.getMessage();
        }
        
        return result;
    }
    

    static class DownloadTask {
        String url;
        String savePath;
        String type;
        
        DownloadTask(String url, String savePath, String type) {
            this.url = url;
            this.savePath = savePath;
            this.type = type;
        }
    }
    
    // Класс для хранения результата скачивания
    static class DownloadResult {
        String fileType;
        String savePath;
        boolean success;
        String errorMessage;
        long fileSize;
        long downloadTime;
    }
}